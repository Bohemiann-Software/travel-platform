package com.travelplatform.service.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.gateway.model.RoomOffer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Hotel offers from LiteAPI / Nuitée Connect (travel API research v1.0, §4).
 *
 * Facts the adapter is built around, all measured in the research activity:
 * the sandbox key goes into the {@code X-API-Key} header, {@code POST /hotels/rates}
 * accepts a city name so no hotel identifiers are needed first, the sandbox
 * allows about five requests per second and answers HTTP 429 above that, and
 * the returned {@code offerId} is short-lived, so it is passed to the booking
 * flow and never stored.
 *
 * Any failure, including an exhausted retry, becomes a
 * {@link ProviderUnavailableException}; the service then answers with seeded
 * fallback data (FR-13) instead of failing the request.
 *
 * Amenities come from a different endpoint than availability: the rates response
 * carries no facilities, so amenityCodesFor reads the provider's static hotel
 * data and maps its numeric {@code facilityIds} onto our amenity codes using
 * {@code provider/liteapi-facility-amenities.json}, generated from the
 * provider's own facility reference list. A facility id that is not in that
 * file is ignored, which is what the ER diagram asks for ("codes that have no
 * match are ignored").
 */
@Slf4j
public class LiteApiHotelProvider implements HotelProvider {

    public static final String SOURCE = "LITEAPI";
    private static final DateTimeFormatter CANCEL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String FACILITY_MAP_LOCATION = "provider/liteapi-facility-amenities.json";

    private final RestClient restClient;
    private final HotelProperties properties;
    private final Map<Integer, String> facilityToAmenity;

    public LiteApiHotelProvider(RestClient restClient, HotelProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
        this.facilityToAmenity = loadFacilityMap();
    }

    /**
     * Facility id to amenity code, generated from the provider's own facility
     * reference list. A missing or unreadable file only means that no amenity is
     * reported, never a failed search, so it must not stop the application.
     */
    private static Map<Integer, String> loadFacilityMap() {
        try (InputStream stream = new ClassPathResource(FACILITY_MAP_LOCATION).getInputStream()) {
            FacilityMap map = new ObjectMapper().readValue(stream, FacilityMap.class);
            Map<Integer, String> parsed = new HashMap<>();
            if (map.facilities() != null) {
                map.facilities().forEach((id, code) -> {
                    try {
                        parsed.put(Integer.valueOf(id), code);
                    } catch (NumberFormatException ignored) {
                        // a non-numeric key cannot be a facility id
                    }
                });
            }
            log.info("LiteApiHotelProvider mapped {} provider facilities onto amenity codes", parsed.size());
            return Map.copyOf(parsed);
        } catch (IOException | RuntimeException cause) {
            log.warn("Facility map {} could not be read, LiteAPI amenities stay empty: {}",
                    FACILITY_MAP_LOCATION, cause.getMessage());
            return Map.of();
        }
    }

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public List<HotelOffer> searchByCity(HotelSearchQuery query) {
        RatesResponse response = postRates(buildRequest(query, null));
        return cheapestPerHotel(mapOffers(response, query));
    }

    @Override
    public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
        RatesResponse response = postRates(buildRequest(query, List.of(externalId)));
        return mapOffers(response, query).stream()
                .filter(offer -> offer.externalId().equalsIgnoreCase(externalId))
                .toList();
    }

    @Override
    public Map<String, Set<String>> amenityCodesFor(Collection<String> externalIds) {
        if (externalIds == null || externalIds.isEmpty() || facilityToAmenity.isEmpty()) {
            return Map.of();
        }
        List<String> ids = externalIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> !id.isBlank())
                .distinct()
                .toList();

        Map<String, Set<String>> codesByHotel = new LinkedHashMap<>();
        int batchSize = Math.max(1, properties.getFacilityBatchSize());
        for (int from = 0; from < ids.size(); from += batchSize) {
            List<String> batch = ids.subList(from, Math.min(from + batchSize, ids.size()));
            StaticHotelsResponse response = getStaticHotels(batch);
            if (response == null || response.data() == null) {
                continue;
            }
            for (StaticHotel hotel : response.data()) {
                if (hotel == null || hotel.id() == null) {
                    continue;
                }
                codesByHotel.put(hotel.id(), mapFacilities(hotel.facilityIds()));
            }
        }
        return codesByHotel;
    }

    /**
     * Description, photographs and nearby landmarks of one hotel, from the
     * provider's static content endpoint.
     *
     * This is a third endpoint, and it is called only from the detail page: a
     * search stays two calls. The content does not depend on the stay, which
     * is why it is a separate call rather than more fields on an offer.
     */
    @Override
    public Optional<HotelContent> contentFor(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return Optional.empty();
        }
        StaticContentResponse response = withRetry("GET /data/hotel", () -> restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/data/hotel")
                        .queryParam("hotelId", externalId)
                        .build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new RetryableProviderException(
                            "LiteAPI answered " + clientResponse.getStatusCode());
                })
                .body(StaticContentResponse.class));

        if (response == null || response.data() == null) {
            return Optional.empty();
        }
        HotelContent content = toContent(response.data());
        return content.description() == null
                && content.images().isEmpty()
                && content.landmarks().isEmpty()
                ? Optional.empty()
                : Optional.of(content);
    }

    /** Visible for testing: the provider's static content mapped onto ours. */
    HotelContent toContent(StaticContent data) {
        List<HotelContent.HotelImage> images = Optional.ofNullable(data.hotelImages())
                .orElse(List.of())
                .stream()
                .filter(image -> image != null && image.url() != null && !image.url().isBlank())
                .sorted(Comparator.comparing(
                        image -> image.order() == null ? Integer.MAX_VALUE : image.order()))
                .limit(properties.getMaxImages())
                .map(image -> new HotelContent.HotelImage(image.url(), captionOf(image)))
                .toList();

        List<HotelContent.Landmark> landmarks = Optional.ofNullable(data.poi())
                .orElse(List.of())
                .stream()
                .filter(poi -> poi != null && poi.name() != null && poi.distanceKm() != null)
                .sorted(Comparator.comparing(Poi::distanceKm))
                .limit(properties.getMaxLandmarks())
                .map(poi -> new HotelContent.Landmark(poi.name(), poi.category(), poi.distanceKm()))
                .toList();

        return new HotelContent(plainText(data.hotelDescription()), images, landmarks);
    }

    /**
     * The provider writes its description as HTML. It is third-party text, so
     * it is turned into plain paragraphs here rather than handed to the
     * browser as markup: the frontend never has to render someone else's HTML,
     * and a page cannot be changed by whatever a hotel puts in its profile.
     */
    static String plainText(String html) {
        if (html == null || html.isBlank()) {
            return null;
        }
        String text = html
                .replaceAll("(?i)<\\s*br\\s*/?>", " ")
                .replaceAll("(?i)</\\s*(p|div|li|h[1-6])\\s*>", "\n\n")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("[ \\t]+", " ")
                .replaceAll(" ?\n ?", "\n")
                .replaceAll("\n{3,}", "\n\n")
                .trim();
        return text.isEmpty() ? null : text;
    }

    private static String captionOf(Image image) {
        String caption = image.caption();
        return caption == null || caption.isBlank() ? null : caption.trim();
    }

    /** Visible for testing: facility ids to our amenity codes, unknown ids dropped. */
    Set<String> mapFacilities(List<Integer> facilityIds) {
        Set<String> codes = new LinkedHashSet<>();
        for (Integer facilityId : Optional.ofNullable(facilityIds).orElse(List.of())) {
            String code = facilityToAmenity.get(facilityId);
            if (code != null) {
                codes.add(code);
            }
        }
        return codes;
    }

    private StaticHotelsResponse getStaticHotels(List<String> hotelIds) {
        return withRetry("GET /data/hotels", () -> restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/data/hotels")
                        .queryParam("hotelIds", String.join(",", hotelIds))
                        .build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new RetryableProviderException(
                            "LiteAPI answered " + clientResponse.getStatusCode());
                })
                .body(StaticHotelsResponse.class));
    }

    private Map<String, Object> buildRequest(HotelSearchQuery query, List<String> hotelIds) {
        Map<String, Object> body = new HashMap<>();
        if (hotelIds == null || hotelIds.isEmpty()) {
            body.put("cityName", query.city());
            body.put("countryCode", query.countryCode());
        } else {
            body.put("hotelIds", hotelIds);
        }
        body.put("checkin", query.checkIn().toString());
        body.put("checkout", query.checkOut().toString());
        body.put("occupancies", List.of(Map.of("adults", query.adults())));
        body.put("currency", query.currency());
        body.put("guestNationality", properties.getGuestNationality());
        body.put("maxRatesPerHotel", hotelIds == null || hotelIds.isEmpty()
                ? properties.getMaxRatesPerHotel()
                : properties.getMaxRatesPerHotelDetail());
        return body;
    }

    /**
     * One call with a bounded retry: the sandbox limit is five requests per
     * second, so a 429 or a server error is retried with exponential backoff
     * before the request is given up on.
     */
    private RatesResponse postRates(Map<String, Object> body) {
        RatesResponse response = withRetry("POST /hotels/rates", () -> restClient.post()
                .uri("/hotels/rates")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new RetryableProviderException(
                            "LiteAPI answered " + clientResponse.getStatusCode());
                })
                .body(RatesResponse.class));
        return response == null ? new RatesResponse(List.of(), List.of(), null) : response;
    }

    private <T> T withRetry(String what, Supplier<T> call) {
        int attempts = Math.max(1, properties.getMaxAttempts());
        RuntimeException lastFailure = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return call.get();
            } catch (RetryableProviderException | org.springframework.web.client.RestClientException cause) {
                lastFailure = cause;
                if (attempt < attempts) {
                    sleep(properties.getRetryBackoffMillis() * attempt);
                    log.warn("LiteAPI {} attempt {} of {} failed ({}), retrying",
                            what, attempt, attempts, cause.getMessage());
                }
            }
        }
        throw new ProviderUnavailableException(
                "LiteAPI " + what + " failed after " + attempts + " attempts", lastFailure);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ProviderUnavailableException("LiteAPI retry was interrupted", interrupted);
        }
    }

    /** Visible for testing: maps a parsed provider response onto our model. */
    List<HotelOffer> mapOffers(RatesResponse response, HotelSearchQuery query) {
        if (response == null || response.data() == null) {
            return List.of();
        }
        Map<String, HotelMeta> metaById = new HashMap<>();
        if (response.hotels() != null) {
            response.hotels().stream()
                    .filter(meta -> meta.id() != null)
                    .forEach(meta -> metaById.put(meta.id(), meta));
        }

        List<HotelOffer> offers = new ArrayList<>();
        for (HotelRates hotelRates : response.data()) {
            if (hotelRates == null || hotelRates.hotelId() == null || hotelRates.roomTypes() == null) {
                continue;
            }
            HotelMeta meta = metaById.get(hotelRates.hotelId());
            for (RoomType roomType : hotelRates.roomTypes()) {
                if (roomType == null || roomType.rates() == null) {
                    continue;
                }
                for (Rate rate : roomType.rates()) {
                    toRoomOffer(roomType, rate, query)
                            .ifPresent(room -> offers.add(toHotelOffer(hotelRates.hotelId(), meta, room)));
                }
            }
        }
        return offers;
    }

    private Optional<RoomOffer> toRoomOffer(RoomType roomType, Rate rate, HotelSearchQuery query) {
        BigDecimal total = firstAmount(rate);
        if (total == null) {
            return Optional.empty();
        }
        String currency = firstCurrency(rate, query.currency());
        List<CancelPolicyInfo> policies = rate.cancellationPolicies() == null
                ? List.of()
                : Optional.ofNullable(rate.cancellationPolicies().cancelPolicyInfos()).orElse(List.of());
        boolean refundable = !policies.isEmpty();
        Instant freeCancellationUntil = policies.stream()
                .map(CancelPolicyInfo::cancelTime)
                .filter(value -> value != null && !value.isBlank())
                .map(this::parseCancelTime)
                .filter(java.util.Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);

        return Optional.of(new RoomOffer(
                roomType.offerId(),
                rate.name(),
                BoardType.fromProviderCode(rate.boardType()),
                rate.boardName(),
                rate.maxOccupancy(),
                total.setScale(2, RoundingMode.HALF_UP),
                currency,
                refundable,
                freeCancellationUntil));
    }

    private HotelOffer toHotelOffer(String hotelId, HotelMeta meta, RoomOffer room) {
        return new HotelOffer(
                SOURCE,
                hotelId,
                meta == null ? hotelId : meta.name(),
                meta == null ? null : meta.cityName(),
                meta == null ? null : upper(meta.countryCode()),
                meta == null ? null : meta.address(),
                meta == null ? null : parseShort(meta.stars()),
                meta == null ? null : parseDouble(meta.rating()),
                meta == null ? null : parseInt(meta.reviewCount()),
                meta == null ? null : meta.mainPhoto(),
                meta == null ? null : meta.thumbnail(),
                Set.of(),
                room);
    }

    private List<HotelOffer> cheapestPerHotel(List<HotelOffer> offers) {
        Map<String, HotelOffer> cheapest = new java.util.LinkedHashMap<>();
        for (HotelOffer offer : offers) {
            cheapest.merge(offer.externalId(), offer, (left, right) ->
                    left.room().totalAmount().compareTo(right.room().totalAmount()) <= 0 ? left : right);
        }
        return List.copyOf(cheapest.values());
    }

    private Instant parseCancelTime(String value) {
        try {
            return LocalDateTime.parse(value.trim(), CANCEL_TIME).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private BigDecimal firstAmount(Rate rate) {
        if (rate.retailRate() == null || rate.retailRate().total() == null || rate.retailRate().total().isEmpty()) {
            return null;
        }
        Double amount = rate.retailRate().total().get(0).amount();
        return amount == null ? null : BigDecimal.valueOf(amount);
    }

    private String firstCurrency(Rate rate, String fallback) {
        if (rate.retailRate() != null && rate.retailRate().total() != null && !rate.retailRate().total().isEmpty()) {
            String currency = rate.retailRate().total().get(0).currency();
            if (currency != null && !currency.isBlank()) {
                return currency;
            }
        }
        return fallback;
    }

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase();
    }

    private static Short parseShort(String value) {
        try {
            short parsed = (short) Double.parseDouble(value);
            return parsed == 0 ? null : parsed;
        } catch (NumberFormatException | NullPointerException ignored) {
            return null;
        }
    }

    private static Double parseDouble(String value) {
        try {
            double parsed = Double.parseDouble(value);
            return parsed == 0 ? null : parsed;
        } catch (NumberFormatException | NullPointerException ignored) {
            return null;
        }
    }

    private static Integer parseInt(String value) {
        try {
            int parsed = (int) Double.parseDouble(value);
            return parsed == 0 ? null : parsed;
        } catch (NumberFormatException | NullPointerException ignored) {
            return null;
        }
    }

    /** Thrown inside the RestClient status handler so the retry loop can see it. */
    private static class RetryableProviderException extends RuntimeException {
        RetryableProviderException(String message) {
            super(message);
        }
    }

    // ---------------------------------------------------------------- provider response shape

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RatesResponse(List<HotelRates> data, List<HotelMeta> hotels, Boolean sandbox) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HotelRates(String hotelId, List<RoomType> roomTypes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoomType(String offerId, String roomTypeId, List<Rate> rates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Rate(
            String name,
            String boardType,
            String boardName,
            Integer maxOccupancy,
            RetailRate retailRate,
            CancellationPolicies cancellationPolicies
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RetailRate(List<Amount> total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Amount(Double amount, String currency) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CancellationPolicies(List<CancelPolicyInfo> cancelPolicyInfos) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CancelPolicyInfo(String cancelTime, Double amount, String currency, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticHotelsResponse(List<StaticHotel> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticHotel(String id, List<Integer> facilityIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FacilityMap(Map<String, String> facilities) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticContentResponse(StaticContent data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StaticContent(String id,
                         String hotelDescription,
                         List<Image> hotelImages,
                         List<Poi> poi) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Image(String url, String caption, Integer order) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Poi(String name, String category, Double distanceKm) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HotelMeta(
            String id,
            String name,
            String address,
            @JsonProperty("city_name") String cityName,
            @JsonProperty("country_code") String countryCode,
            String stars,
            String rating,
            @JsonProperty("review_count") String reviewCount,
            @JsonProperty("main_photo") String mainPhoto,
            String thumbnail
    ) {
    }
}
