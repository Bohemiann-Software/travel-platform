package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.pricing.BookingPriceResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A traveller removes a finished booking from My bookings; the booking itself is kept. */
class BookingDeleteTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");

    private BookingRepository bookingRepository;
    private BookingService service;

    @BeforeEach
    void setUp() {
        bookingRepository = mock(BookingRepository.class);
        CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
        when(currentUser.currentUserId()).thenReturn(5L);
        service = new BookingService(
                bookingRepository,
                mock(BookingTransitioner.class),
                mock(BookingMapper.class),
                currentUser,
                mock(BookingNumberGenerator.class),
                mock(BookingProperties.class),
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(BookingPriceResolver.class),
                mock(PackageCapacityService.class),
                mock(HotelService.class),
                mock(FareConditionsLookup.class),
                mock(UserRepository.class),
                mock(EmailService.class));
    }

    private Booking booking(BookingStatus status) {
        Booking booking = Booking.builder().status(status).build();
        when(bookingRepository.findByIdAndUserId(9L, 5L)).thenReturn(Optional.of(booking));
        return booking;
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"COMPLETED", "CANCELLED", "EXPIRED"})
    void hidesAFinishedBookingAndKeepsTheRow(BookingStatus status) {
        Booking booking = booking(status);

        service.deleteForCurrentUser(9L);

        assertThat(booking.getDeletedByUserAt()).isEqualTo(NOW);
        verify(bookingRepository).save(booking);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING_PAYMENT", "CONFIRMED"})
    void refusesABookingThatIsStillActive(BookingStatus status) {
        Booking booking = booking(status);

        assertThatThrownBy(() -> service.deleteForCurrentUser(9L))
                .isInstanceOf(InvalidBookingStateException.class);

        assertThat(booking.getDeletedByUserAt()).isNull();
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void doesNotFindABookingThatWasAlreadyRemovedOrIsNotTheirs() {
        Booking removed = booking(BookingStatus.CANCELLED);
        removed.setDeletedByUserAt(NOW);

        assertThatThrownBy(() -> service.deleteForCurrentUser(9L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deleteForCurrentUser(10L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listsOnlyTheBookingsThatWereNotRemoved() {
        when(bookingRepository.findByUserIdAndDeletedByUserAtIsNullOrderByCreatedAtDesc(5L)).thenReturn(List.of());

        assertThat(service.listForCurrentUser()).isEmpty();
    }

    private static Booking withId(Long id) {
        Booking booking = Booking.builder().build();
        booking.setId(id);
        return booking;
    }

    @Test
    void numbersTheBookingsInTheOrderTheTravellerGave() {
        Booking first = withId(1L);
        Booking second = withId(2L);
        Booking third = withId(3L);
        when(bookingRepository.findByUserIdAndDeletedByUserAtIsNullOrderByCreatedAtDesc(5L))
                .thenReturn(List.of(first, second, third));

        // 99 is not theirs and 2 appears twice: both are ignored
        service.saveOrder(List.of(3L, 99L, 1L, 2L, 2L));

        assertThat(third.getUserSortOrder()).isEqualTo(0);
        assertThat(first.getUserSortOrder()).isEqualTo(1);
        assertThat(second.getUserSortOrder()).isEqualTo(2);
        verify(bookingRepository).saveAll(any());
    }
}
