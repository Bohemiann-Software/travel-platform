package com.travelplatform.service;

import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.service.gateway.model.HotelOffer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writes the local hotel catalog, which is what the recommendations rank (WBS-9.1).
 *
 * A new hotel is stored with everything the provider told us. A hotel that is already stored keeps its values and
 * only gets the ones it is missing, because a row may have been written from a booking that knew no more than a name
 * and a city. The price level is the exception: it is relative to a search, so a newer one replaces the old one.
 */
@Service
@RequiredArgsConstructor
public class HotelCatalogService {

    private final HotelRepository hotels;
    private final AmenityRepository amenities;

    /**
     * @param amenityCodes codes of our reference list; unknown codes are ignored
     * @param priceLevel   1 to 5 compared with other hotels, or null when there was nothing to compare with
     */
    public record Entry(HotelOffer offer, Set<String> amenityCodes, Short priceLevel) {
        public Entry {
            Objects.requireNonNull(offer, "offer");
            amenityCodes = amenityCodes == null ? Set.of() : Set.copyOf(amenityCodes);
        }
    }

    @Transactional
    public Hotel store(Entry entry) {
        HotelOffer offer = entry.offer();
        Hotel stored = hotels.findBySourceAndExternalId(offer.source(), offer.externalId()).orElse(null);
        return write(entry, stored, amenitiesByCode(entry.amenityCodes()));
    }

    /** Stores a page of search results with one read for the hotels and one for the amenities. */
    @Transactional
    public void storeAll(List<Entry> entries) {
        Map<String, Amenity> known = amenitiesByCode(entries.stream()
                .flatMap(entry -> entry.amenityCodes().stream()).collect(Collectors.toSet()));
        entries.stream().collect(Collectors.groupingBy(entry -> entry.offer().source())).forEach((source, group) -> {
            Set<String> ids = group.stream().map(entry -> entry.offer().externalId()).collect(Collectors.toSet());
            Map<String, Hotel> stored = hotels.findBySourceAndExternalIdIn(source, ids).stream()
                    .collect(Collectors.toMap(Hotel::getExternalId, Function.identity()));
            for (Entry entry : group) {
                String id = entry.offer().externalId();
                stored.put(id, write(entry, stored.get(id), known));
            }
        });
    }

    private Hotel write(Entry entry, Hotel stored, Map<String, Amenity> known) {
        Hotel hotel = stored != null ? stored : Hotel.builder()
                .source(entry.offer().source())
                .externalId(entry.offer().externalId())
                .name(cut(entry.offer().name(), 200))
                .city("")
                .country("")
                .build();
        fillMissing(hotel, entry, known);
        return stored != null ? stored : hotels.save(hotel);
    }

    private static void fillMissing(Hotel hotel, Entry entry, Map<String, Amenity> known) {
        HotelOffer offer = entry.offer();
        if (isBlank(hotel.getCity()) && !isBlank(offer.city())) {
            hotel.setCity(cut(offer.city(), 100));
        }
        if (isBlank(hotel.getCountry()) && !isBlank(offer.country())) {
            hotel.setCountry(cut(offer.country(), 100));
        }
        if (isBlank(hotel.getAddress())) {
            hotel.setAddress(cut(offer.address(), 300));
        }
        if (hotel.getStars() == null && offer.stars() != null && offer.stars() >= 1 && offer.stars() <= 5) {
            hotel.setStars(offer.stars());
        }
        if (isBlank(hotel.getMainPhotoUrl())) {
            hotel.setMainPhotoUrl(url(offer.mainPhotoUrl()));
        }
        if (isBlank(hotel.getThumbnailUrl())) {
            hotel.setThumbnailUrl(url(offer.thumbnailUrl()));
        }
        if (entry.priceLevel() != null) {
            hotel.setPriceLevel(entry.priceLevel());
        }
        if (hotel.getAmenities() == null || hotel.getAmenities().isEmpty()) {
            Set<Amenity> found = entry.amenityCodes().stream()
                    .map(code -> known.get(normalized(code)))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(HashSet::new));
            if (!found.isEmpty()) {
                hotel.setAmenities(found);
            }
        }
    }

    private Map<String, Amenity> amenitiesByCode(Collection<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }
        Set<String> wanted = codes.stream().map(HotelCatalogService::normalized).collect(Collectors.toSet());
        return amenities.findByCodeIn(wanted).stream()
                .collect(Collectors.toMap(amenity -> normalized(amenity.getCode()), Function.identity(), (a, b) -> a));
    }

    private static String normalized(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** Provider texts are cut to the column length, so one long value cannot stop a whole page from being stored. */
    private static String cut(String text, int maxLength) {
        return text == null || text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    /** Half an address is no address. */
    private static String url(String address) {
        return address == null || address.length() > 500 ? null : address;
    }
}
