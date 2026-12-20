package com.travelplatform.service.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.model.BoardType;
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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Hotel offers from seeded data in {@code classpath:mock/mock-hotels.json}.
 *
 * It exists for three reasons (travel API research v1.0, section 5):
 * tests and CI must never call a sandbox, the demo must survive a provider
 * outage or a rate limit, and development must be possible without an API key.
 * It is also the fallback the service falls back to when the real provider
 * fails, in which case the response is flagged as fallback data (FR-13).
 *
 * The seeded prices are nightly, so a longer stay costs proportionally more and
 * the totals in the response stay consistent with the dates that were searched.
 */
@Slf4j
public class MockHotelProvider implements HotelProvider {

    public static final String SOURCE = "MOCK";
    private static final String DATA_LOCATION = "mock/mock-hotels.json";

    private final List<SeededHotel> hotels;

    public MockHotelProvider(ObjectMapper objectMapper) {
        this.hotels = load(objectMapper);
        log.info("MockHotelProvider loaded {} seeded hotels from {}", hotels.size(), DATA_LOCATION);
    }

    private static List<SeededHotel> load(ObjectMapper objectMapper) {
        try (InputStream stream = new ClassPathResource(DATA_LOCATION).getInputStream()) {
            SeededData data = objectMapper.readValue(stream, SeededData.class);
            return data.hotels() == null ? List.of() : List.copyOf(data.hotels());
        } catch (IOException cause) {
            throw new IllegalStateException("Seeded hotel data " + DATA_LOCATION + " could not be read", cause);
        }
    }

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public List<HotelOffer> searchByCity(HotelSearchQuery query) {
        List<HotelOffer> offers = new ArrayList<>();
        for (SeededHotel hotel : hotels) {
            if (!matchesCity(hotel, query)) {
                continue;
            }
            toOffers(hotel, query).stream()
                    .min(Comparator.comparing(offer -> offer.room().totalAmount()))
                    .ifPresent(offers::add);
        }
        return offers;
    }

    @Override
    public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
        return hotels.stream()
                .filter(hotel -> hotel.externalId().equalsIgnoreCase(externalId))
                .findFirst()
                .map(hotel -> toOffers(hotel, query))
                .orElseGet(List::of);
    }

    @Override
    public Map<String, Set<String>> amenityCodesFor(Collection<String> externalIds) {
        if (externalIds == null || externalIds.isEmpty()) {
            return Map.of();
        }
        Set<String> wanted = new LinkedHashSet<>();
        for (String id : externalIds) {
            if (id != null && !id.isBlank()) {
                wanted.add(id.toLowerCase(Locale.ROOT));
            }
        }
        if (wanted.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<String>> codes = new HashMap<>();
        for (SeededHotel hotel : hotels) {
            if (hotel.externalId() != null && wanted.contains(hotel.externalId().toLowerCase(Locale.ROOT))) {
                codes.put(hotel.externalId(), amenityCodes(hotel));
            }
        }
        return codes;
    }

    private boolean matchesCity(SeededHotel hotel, HotelSearchQuery query) {
        if (query.city() == null || query.city().isBlank()) {
            return true;
        }
        return hotel.city() != null
                && hotel.city().toLowerCase(Locale.ROOT).contains(query.city().trim().toLowerCase(Locale.ROOT));
    }

    private List<HotelOffer> toOffers(SeededHotel hotel, HotelSearchQuery query) {
        long nights = query.nights();
        List<HotelOffer> offers = new ArrayList<>();
        for (SeededRoom room : hotel.rooms()) {
            if (room.maxOccupancy() != null && room.maxOccupancy() < query.adults()) {
                continue;
            }
            BigDecimal total = BigDecimal.valueOf(room.nightlyAmount())
                    .multiply(BigDecimal.valueOf(nights))
                    .multiply(BigDecimal.valueOf(Math.max(query.rooms(), 1)))
                    .setScale(2, RoundingMode.HALF_UP);
            Instant freeCancellationUntil = null;
            if (room.refundable() && room.freeCancellationHoursBeforeCheckIn() != null) {
                freeCancellationUntil = query.checkIn().atStartOfDay(ZoneOffset.UTC)
                        .minusHours(room.freeCancellationHoursBeforeCheckIn())
                        .toInstant();
            }
            RoomOffer roomOffer = new RoomOffer(
                    room.offerId(),
                    room.roomName(),
                    BoardType.fromProviderCode(room.boardType()),
                    room.boardName(),
                    room.maxOccupancy(),
                    total,
                    room.currency(),
                    room.refundable(),
                    freeCancellationUntil);
            offers.add(new HotelOffer(
                    SOURCE,
                    hotel.externalId(),
                    hotel.name(),
                    hotel.city(),
                    hotel.country(),
                    hotel.address(),
                    hotel.stars(),
                    hotel.providerRating(),
                    hotel.providerReviewCount(),
                    hotel.mainPhotoUrl(),
                    hotel.thumbnailUrl(),
                    amenityCodes(hotel),
                    roomOffer,
                    hotel.latitude(),
                    hotel.longitude()));
        }
        return offers;
    }

    private Set<String> amenityCodes(SeededHotel hotel) {
        return hotel.amenityCodes() == null ? Set.of() : Set.copyOf(hotel.amenityCodes());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeededData(List<SeededHotel> hotels) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeededHotel(
            String externalId,
            String name,
            String city,
            String country,
            String address,
            Short stars,
            Double providerRating,
            Integer providerReviewCount,
            String mainPhotoUrl,
            String thumbnailUrl,
            List<String> amenityCodes,
            List<SeededRoom> rooms,
            Double latitude,
            Double longitude
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeededRoom(
            String offerId,
            String roomName,
            String boardType,
            String boardName,
            Integer maxOccupancy,
            double nightlyAmount,
            String currency,
            boolean refundable,
            Integer freeCancellationHoursBeforeCheckIn
    ) {
    }
}
