package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.LiteApiModels.CancelPolicyInfo;
import com.travelplatform.service.gateway.LiteApiModels.CancellationPolicies;
import com.travelplatform.service.gateway.LiteApiModels.FacilityMap;
import com.travelplatform.service.gateway.LiteApiModels.HotelMeta;
import com.travelplatform.service.gateway.LiteApiModels.HotelRates;
import com.travelplatform.service.gateway.LiteApiModels.Image;
import com.travelplatform.service.gateway.LiteApiModels.Poi;
import com.travelplatform.service.gateway.LiteApiModels.Rate;
import com.travelplatform.service.gateway.LiteApiModels.RatesResponse;
import com.travelplatform.service.gateway.LiteApiModels.RoomType;
import com.travelplatform.service.gateway.LiteApiModels.StaticContent;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.gateway.model.RoomOffer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Translates LiteAPI wire payloads into normalized gateway models and maps
 * LiteAPI numeric facility IDs onto our seeded amenity reference codes.
 */
@Slf4j
class LiteApiMapper {

    private static final DateTimeFormatter CANCEL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String FACILITY_MAP_LOCATION = "provider/liteapi-facility-amenities.json";

    private final HotelProperties properties;
    private final Map<Integer, String> facilityToAmenity;

    LiteApiMapper(HotelProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.facilityToAmenity = loadFacilityMap(objectMapper);
    }

    boolean hasFacilityMap() {
        return !facilityToAmenity.isEmpty();
    }

    /**
     * Facility id to amenity code, generated from the provider's own facility
     * reference list. A missing or unreadable file only means that no amenity is
     * reported, never a failed search, so it must not stop the application.
     */
    private static Map<Integer, String> loadFacilityMap(ObjectMapper objectMapper) {
        try (InputStream stream = new ClassPathResource(FACILITY_MAP_LOCATION).getInputStream()) {
            FacilityMap map = objectMapper.readValue(stream, FacilityMap.class);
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
            log.info("LiteApiMapper mapped {} provider facilities onto amenity codes", parsed.size());
            return Map.copyOf(parsed);
        } catch (IOException | RuntimeException cause) {
            log.warn("Facility map {} could not be read, LiteAPI amenities stay empty: {}",
                    FACILITY_MAP_LOCATION, cause.getMessage());
            return Map.of();
        }
    }

    List<HotelOffer> mapOffers(RatesResponse response, HotelSearchQuery query) {
        if (response == null || response.data() == null) {
            return List.of();
        }
        Map<String, HotelMeta> metaById = new HashMap<>();
        if (response.hotels() != null) {
            response.hotels().stream()
                    .filter(meta -> meta != null && meta.id() != null)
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
                    if (rate == null) {
                        continue;
                    }
                    toRoomOffer(roomType, rate, query)
                            .ifPresent(room -> offers.add(toHotelOffer(hotelRates.hotelId(), meta, query, room)));
                }
            }
        }
        return offers;
    }

    List<HotelOffer> cheapestPerHotel(List<HotelOffer> offers) {
        Map<String, HotelOffer> cheapest = new LinkedHashMap<>();
        for (HotelOffer offer : offers) {
            cheapest.merge(offer.externalId(), offer, (left, right) ->
                    left.room().totalAmount().compareTo(right.room().totalAmount()) <= 0 ? left : right);
        }
        return List.copyOf(cheapest.values());
    }

    Set<String> mapFacilities(List<Integer> facilityIds) {
        Set<String> codes = new LinkedHashSet<>();
        for (Integer facilityId : Optional.ofNullable(facilityIds).orElse(List.of())) {
            String code = facilityToAmenity.get(facilityId);
            if (code != null) {
                codes.add(code);
            }
        }
        return Set.copyOf(codes);
    }

    HotelContent toContent(StaticContent data) {
        Map<String, HotelContent.HotelImage> uniqueImages = new LinkedHashMap<>();
        Optional.ofNullable(data.hotelImages())
                .orElse(List.of())
                .stream()
                .filter(image -> image != null && image.url() != null && !image.url().isBlank())
                .sorted(Comparator
                        .comparing((Image image) -> !Boolean.TRUE.equals(image.defaultImage()))
                        .thenComparing(image -> image.order() == null ? Integer.MAX_VALUE : image.order()))
                .forEach(image -> {
                    String url = image.url().trim();
                    uniqueImages.putIfAbsent(url, new HotelContent.HotelImage(url, captionOf(image)));
                });

        List<HotelContent.HotelImage> images = uniqueImages.values().stream()
                .limit(Math.max(1, properties.getMaxImages()))
                .toList();

        List<HotelContent.Landmark> landmarks = Optional.ofNullable(data.poi())
                .orElse(List.of())
                .stream()
                .filter(poi -> poi != null && poi.name() != null && poi.distanceKm() != null)
                .sorted(Comparator.comparing(Poi::distanceKm))
                .limit(Math.max(1, properties.getMaxLandmarks()))
                .map(poi -> new HotelContent.Landmark(poi.name(), poi.category(), poi.distanceKm()))
                .toList();

        return new HotelContent(plainText(data.hotelDescription()), images, landmarks, toProfile(data));
    }

    private static HotelContent.HotelProfile toProfile(StaticContent data) {
        String name = trimToNull(data.name());
        String city = trimToNull(data.city());
        String countryCode = upper(trimToNull(data.country()));
        String address = trimToNull(data.address());
        Short stars = parseStars(data.starRating());
        Double rating = parseDouble(data.rating());
        Integer reviewCount = parseInt(data.reviewCount());
        String mainPhoto = trimToNull(data.mainPhoto());
        String thumbnail = trimToNull(data.thumbnail());
        Double latitude = data.location() == null ? null : data.location().latitude();
        Double longitude = data.location() == null ? null : data.location().longitude();

        if (name == null && city == null && countryCode == null && address == null
                && stars == null && rating == null && reviewCount == null
                && mainPhoto == null && thumbnail == null
                && latitude == null && longitude == null) {
            return null;
        }
        return new HotelContent.HotelProfile(
                name, city, countryCode, address, stars,
                rating, reviewCount, mainPhoto, thumbnail, latitude, longitude);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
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

    private Optional<RoomOffer> toRoomOffer(RoomType roomType, Rate rate, HotelSearchQuery query) {
        BigDecimal total = firstAmount(rate);
        if (total == null) {
            return Optional.empty();
        }
        String currency = firstCurrency(rate, query.currency());
        CancellationPolicies cancellation = rate.cancellationPolicies();
        List<CancelPolicyInfo> policies = cancellation == null
                ? List.of()
                : Optional.ofNullable(cancellation.cancelPolicyInfos()).orElse(List.of());
        boolean refundable = isRefundable(cancellation, policies);
        Instant freeCancellationUntil = refundable
                ? policies.stream()
                        .map(CancelPolicyInfo::cancelTime)
                        .filter(value -> value != null && !value.isBlank())
                        .map(LiteApiMapper::parseCancelTime)
                        .filter(Objects::nonNull)
                        .min(Comparator.naturalOrder())
                        .orElse(null)
                : null;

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

    private static boolean isRefundable(CancellationPolicies cancellation, List<CancelPolicyInfo> policies) {
        if (cancellation != null && cancellation.refundableTag() != null && !cancellation.refundableTag().isBlank()) {
            return "RFN".equalsIgnoreCase(cancellation.refundableTag().trim());
        }
        return !policies.isEmpty();
    }

    private HotelOffer toHotelOffer(String hotelId, HotelMeta meta, HotelSearchQuery query, RoomOffer room) {
        String name = firstNonBlank(meta == null ? null : meta.name(), hotelId);
        String city = firstNonBlank(meta == null ? null : meta.cityName(), query.city());
        String country = upper(firstNonBlank(meta == null ? null : meta.countryCode(), query.countryCode()));

        return new HotelOffer(
                LiteApiHotelProvider.SOURCE,
                hotelId,
                name,
                city,
                country,
                meta == null ? null : meta.address(),
                meta == null ? null : parseStars(meta.stars()),
                meta == null ? null : parseDouble(meta.rating()),
                meta == null ? null : parseInt(meta.reviewCount()),
                meta == null ? null : meta.mainPhoto(),
                meta == null ? null : meta.thumbnail(),
                Set.of(),
                room,
                meta == null ? null : meta.latitude(),
                meta == null ? null : meta.longitude());
    }

    private static String captionOf(Image image) {
        String caption = image.caption();
        return caption == null || caption.isBlank() ? null : caption.trim();
    }

    private static Instant parseCancelTime(String value) {
        try {
            return LocalDateTime.parse(value.trim(), CANCEL_TIME).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static BigDecimal firstAmount(Rate rate) {
        if (rate.retailRate() == null || rate.retailRate().total() == null || rate.retailRate().total().isEmpty()) {
            return null;
        }
        Double amount = rate.retailRate().total().get(0).amount();
        return amount == null ? null : BigDecimal.valueOf(amount);
    }

    private static String firstCurrency(Rate rate, String fallback) {
        if (rate.retailRate() != null && rate.retailRate().total() != null && !rate.retailRate().total().isEmpty()) {
            String currency = rate.retailRate().total().get(0).currency();
            if (currency != null && !currency.isBlank()) {
                return currency.trim().toUpperCase(Locale.ROOT);
            }
        }
        return upper(fallback);
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return fallback;
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    /** Official hotel star ratings must stay within 1..5 to match the DB constraint. */
    private static Short parseStars(String value) {
        try {
            short parsed = (short) Double.parseDouble(value);
            return (parsed >= 1 && parsed <= 5) ? parsed : null;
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
}
