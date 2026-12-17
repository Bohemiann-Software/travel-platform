package com.travelplatform.service.recommendation;

import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.TravelStyle;
import com.travelplatform.entity.UserPreference;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Everything the recommender knows about one user: the stored preferences (FR-42) and the hotels and packages of the
 * user's bookings (booking history). Every part may be empty.
 *
 * @param budgetLevel 1-5 or null
 * @param travelStyle may be null
 */
public record UserProfile(Set<String> preferredCities, Integer budgetLevel, TravelStyle travelStyle,
                          Set<String> preferredAmenities, List<HotelFeatures> bookedHotels,
                          List<PackageFeatures> bookedPackages) {

    public UserProfile {
        preferredCities = preferredCities == null ? Set.of() : Set.copyOf(preferredCities);
        preferredAmenities = preferredAmenities == null ? Set.of() : Set.copyOf(preferredAmenities);
        bookedHotels = bookedHotels == null ? List.of() : List.copyOf(bookedHotels);
        bookedPackages = bookedPackages == null ? List.of() : List.copyOf(bookedPackages);
    }

    /** Build an immutable snapshot from already loaded data. Repeat bookings contribute once per stay. */
    public static UserProfile from(long userId, UserPreference preference, List<Booking> bookings,
                                   Function<Booking, HotelFeatures> hotelLookup, Map<Long, PackageFeatures> packages) {
        if (preference != null && !Objects.equals(preference.getUserId(), userId)) {
            throw new IllegalArgumentException("Preferences belong to another user");
        }
        List<HotelFeatures> stays = new ArrayList<>();
        List<PackageFeatures> trips = new ArrayList<>();
        for (Booking booking : bookings) {
            if (!Objects.equals(booking.getUserId(), userId)
                    || (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.COMPLETED)) {
                continue;
            }
            if (booking.getItemType() == BookingItemType.HOTEL) {
                HotelFeatures hotel = hotelLookup.apply(booking);
                if (hotel != null) {
                    stays.add(hotel);
                }
            } else if (booking.getItemType() == BookingItemType.PACKAGE && booking.getPackageId() != null) {
                PackageFeatures trip = packages.get(booking.getPackageId());
                if (trip != null) {
                    trips.add(trip);
                }
            }
        }
        if (preference == null) {
            return new UserProfile(Set.of(), null, null, Set.of(), stays, trips);
        }
        Integer budget = preference.getBudgetLevel() == null ? null : preference.getBudgetLevel().intValue();
        Set<String> codes = preference.getPreferredAmenities().stream().map(Amenity::getCode).collect(Collectors.toSet());
        return new UserProfile(preference.getPreferredCities(), budget, preference.getTravelStyle(), codes, stays, trips);
    }

    /** A user with no preferences and no bookings. */
    public static UserProfile empty() {
        return new UserProfile(Set.of(), null, null, Set.of(), List.of(), List.of());
    }
}
