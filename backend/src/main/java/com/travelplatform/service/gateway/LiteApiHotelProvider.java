package com.travelplatform.service.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.gateway.model.RoomOffer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
 * fallback data (FR-11) instead of failing the request.
 *
 * Known gap: amenities are not filled from this provider yet. LiteAPI returns
 * numeric {@code facilityIds} in its static hotel data and the mapping from
 * those ids onto our amenity codes still has to be taken from the provider's
 * facility list. Until then no amenity is invented here, which is what the ER
 * diagram asks for ("codes that have no match are ignored").
 */
@Slf4j
public class LiteApiHotelProvider implements HotelProvider {

    public static final String SOURCE = "LITEAPI";
    private static final DateTimeFormatter CANCEL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RestClient restClient;
    private final HotelProperties properties;

    public LiteApiHotelProvider(RestClient restClient, HotelProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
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
        int attempts = Math.max(1, properties.getMaxAttempts());
        RuntimeException lastFailure = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                RatesResponse response = restClient.post()
                        .uri("/hotels/rates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                            throw new RetryableProviderException(
                                    "LiteAPI answered " + clientResponse.getStatusCode());
                        })
                        .body(RatesResponse.class);
                return response == null ? new RatesResponse(List.of(), List.of(), null) : response;
            } catch (RetryableProviderException | org.springframework.web.client.RestClientException cause) {
                lastFailure = cause;
                if (attempt < attempts) {
                    sleep(properties.getRetryBackoffMillis() * attempt);
                    log.warn("LiteAPI attempt {} of {} failed ({}), retrying", attempt, attempts,
                            cause.getMessage());
                }
            }
        }
        throw new ProviderUnavailableException(
                "LiteAPI could not be reached after " + attempts + " attempts", lastFailure);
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
