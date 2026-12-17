package com.travelplatform.service.recommendation;

import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.TravelStyle;
import com.travelplatform.entity.UserPreference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class UserProfileTest {
    private final HotelFeatures hotel = new HotelFeatures(1L, "Rome", 2, 3, Set.of("WIFI"));
    private final PackageFeatures trip = new PackageFeatures(1, "Oslo", BigDecimal.TEN, 4, Set.of(), true);

    private UserProfile profile(UserPreference preference, Booking... history) {
        return UserProfile.from(7L, preference, List.of(history),
                booking -> hotel.id().equals(booking.getHotelId()) ? hotel : null, Map.of(1L, trip));
    }

    @Test
    void readsSavedPreferencesWithoutRequiringBookings() {
        var preference = new UserPreference(7L);
        preference.replace((short) 4, TravelStyle.BUSINESS, Set.of("Rome", "Paris"),
                Set.of(Amenity.builder().code("WIFI").name("Wi-Fi").build()), Instant.EPOCH);
        var user = profile(preference);
        assertThat(user.preferredCities()).containsExactlyInAnyOrder("Rome", "Paris");
        assertThat(user.budgetLevel()).isEqualTo(4);
        assertThat(user.travelStyle()).isEqualTo(TravelStyle.BUSINESS);
        assertThat(user.preferredAmenities()).containsExactly("WIFI");
        assertThat(user.bookedHotels()).isEmpty();
        assertThat(user.bookedPackages()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(BookingStatus.class)
    void onlyConfirmedAndCompletedBookingsContributeToHistory(BookingStatus status) {
        var user = profile(null,
                Booking.builder().userId(7L).status(status).itemType(BookingItemType.HOTEL).hotelId(1L).build(),
                Booking.builder().userId(7L).status(status).itemType(BookingItemType.PACKAGE).packageId(1L).build());
        if (status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED) {
            assertThat(user.bookedHotels()).containsExactly(hotel);
            assertThat(user.bookedPackages()).containsExactly(trip);
        } else {
            assertThat(user).isEqualTo(UserProfile.empty());
        }
    }

    @Test
    void ignoresFlightsUnknownItemsAndOtherUsersHistory() {
        var user = profile(null,
                Booking.builder().userId(7L).status(BookingStatus.CONFIRMED).itemType(BookingItemType.FLIGHT).build(),
                Booking.builder().userId(7L).status(BookingStatus.CONFIRMED).itemType(BookingItemType.HOTEL).build(),
                Booking.builder().userId(7L).status(BookingStatus.COMPLETED).itemType(BookingItemType.PACKAGE)
                        .packageId(9L).build(),
                Booking.builder().userId(8L).status(BookingStatus.COMPLETED).itemType(BookingItemType.HOTEL)
                        .hotelId(1L).build());
        assertThat(user).isEqualTo(UserProfile.empty());
        assertThatIllegalArgumentException().isThrownBy(() -> profile(new UserPreference(8L)));
    }
}
