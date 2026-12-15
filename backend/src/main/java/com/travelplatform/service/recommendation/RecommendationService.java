package com.travelplatform.service.recommendation;

import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.Hotel;
import com.travelplatform.repository.RecommendationRepository;
import com.travelplatform.repository.RecommendationRepository.PackageRow;
import com.travelplatform.repository.UserPreferenceRepository;
import com.travelplatform.service.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Rank a consistent snapshot of the authenticated traveler's history, preferences and local catalog. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RecommendationService {
    private final CurrentUserProvider currentUser;
    private final UserPreferenceRepository preferences;
    private final RecommendationRepository repository;
    private final Recommender engine = new Recommender();

    public List<Recommendation> recommendHotels() {
        return recommendHotels(Recommender.DEFAULT_LIMIT);
    }

    public List<Recommendation> recommendHotels(int limit) {
        long userId = currentUser.currentUserId();
        var history = repository.history(userId);
        var hotels = new HotelIndex(repository.hotels());
        Map<Long, PackageFeatures> packages = history.stream().anyMatch(b -> b.getItemType() == BookingItemType.PACKAGE)
                ? packageFeatures(repository.packages(), hotels) : Map.of();
        var profile = profile(userId, history, hotels, packages);
        return engine.recommendHotels(profile, List.copyOf(hotels.byId.values()), repository::hotelPopularity, limit);
    }

    public List<Recommendation> recommendPackages() {
        return recommendPackages(Recommender.DEFAULT_LIMIT);
    }

    public List<Recommendation> recommendPackages(int limit) {
        long userId = currentUser.currentUserId();
        var rows = repository.packages();
        if (rows.isEmpty()) {
            return List.of();
        }
        var hotels = new HotelIndex(repository.hotels());
        var packages = packageFeatures(rows, hotels);
        var profile = profile(userId, repository.history(userId), hotels, packages);
        return engine.recommendPackages(profile, List.copyOf(packages.values()), repository::packagePopularity, limit);
    }

    private UserProfile profile(long userId, List<Booking> history, HotelIndex hotels,
                                Map<Long, PackageFeatures> packages) {
        return UserProfile.from(userId, preferences.findById(userId).orElse(null), history, hotels::resolve, packages);
    }

    private static Map<Long, PackageFeatures> packageFeatures(List<PackageRow> rows, HotelIndex hotels) {
        var grouped = rows.stream().collect(Collectors.groupingBy(PackageRow::id));
        Map<Long, PackageFeatures> result = new HashMap<>();
        grouped.forEach((id, stays) -> {
            PackageRow trip = stays.get(0);
            Set<String> codes = new HashSet<>();
            for (PackageRow stay : stays) {
                HotelFeatures hotel = hotels.byId.get(stay.hotelId());
                if (hotel != null) {
                    codes.addAll(hotel.amenityCodes());
                }
            }
            result.put(id, new PackageFeatures(id, trip.destination(), trip.pricePerPerson(),
                    trip.durationDays(), codes, trip.active()));
        });
        return result;
    }

    private record ExternalHotel(String source, String externalId) {}

    private static final class HotelIndex {
        private final Map<Long, HotelFeatures> byId = new HashMap<>();
        private final Map<ExternalHotel, HotelFeatures> byProvider = new HashMap<>();

        HotelIndex(List<Hotel> hotels) {
            for (Hotel hotel : hotels) {
                var codes = hotel.getAmenities().stream().map(Amenity::getCode).collect(Collectors.toSet());
                var features = new HotelFeatures(hotel.getId(), hotel.getCity(),
                        hotel.getPriceLevel() == null ? null : hotel.getPriceLevel().intValue(),
                        hotel.getStars() == null ? null : hotel.getStars().intValue(), codes);
                byId.put(hotel.getId(), features);
                byProvider.put(new ExternalHotel(hotel.getSource(), hotel.getExternalId()), features);
            }
        }

        // The external offer ID identifies a room offer. Only the provider + external hotel ID identifies a hotel.
        HotelFeatures resolve(Booking booking) {
            HotelFeatures local = byId.get(booking.getHotelId());
            var snapshot = booking.getSnapshotDetails();
            if (local != null || snapshot == null) {
                return local;
            }
            if (snapshot.get("source") instanceof String source && snapshot.get("externalId") instanceof String id) {
                HotelFeatures match = byProvider.get(new ExternalHotel(source, id));
                if (match != null) {
                    return match;
                }
            }
            if (snapshot.get("city") instanceof String city && !city.isBlank()) {
                return new HotelFeatures(null, city, null, null, Set.of());
            }
            return null;
        }
    }
}
