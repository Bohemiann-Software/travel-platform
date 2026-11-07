package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingTransitionerTest {

    private static final Instant NOW = Instant.parse("2026-11-07T10:00:00Z");

    @Mock
    private BookingRepository bookingRepository;

    private BookingTransitioner transitioner;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        transitioner = new BookingTransitioner(bookingRepository, clock);
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = Booking.builder().status(status).build();
        booking.setId(5L);
        return booking;
    }

    @Test
    @DisplayName("apply changes the status and saves for an allowed transition")
    void apply_validTransition_changesStatusAndSaves() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING_PAYMENT);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking result = transitioner.apply(5L, BookingStatus.CONFIRMED);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(bookingRepository).save(booking);
    }

    @Test
    @DisplayName("apply to CANCELLED sets cancelledAt from the clock")
    void apply_toCancelled_setsCancelledAt() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING_PAYMENT);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking result = transitioner.apply(5L, BookingStatus.CANCELLED);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(result.getCancelledAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("apply to a status other than CANCELLED leaves cancelledAt empty")
    void apply_toOtherStatus_doesNotSetCancelledAt() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING_PAYMENT);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking result = transitioner.apply(5L, BookingStatus.EXPIRED);

        assertThat(result.getCancelledAt()).isNull();
    }

    @Test
    @DisplayName("apply rejects a forbidden transition, keeps the status and does not save")
    void apply_invalidTransition_throwsAndDoesNotSave() {
        Booking booking = bookingWithStatus(BookingStatus.EXPIRED);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> transitioner.apply(5L, BookingStatus.CONFIRMED))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessage("Cannot change booking from EXPIRED to CONFIRMED");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("apply throws ResourceNotFoundException when the booking does not exist")
    void apply_missingBooking_throwsResourceNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transitioner.apply(99L, BookingStatus.CONFIRMED))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Booking not found with id: 99");
    }
}
