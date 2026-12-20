package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Applies one status change to one booking in its own transaction.
 * The status is checked again inside the transaction, and the booking's version
 * guards against a concurrent change (for example a payment arriving while the
 * scheduler expires the same booking).
 */
@Service
@RequiredArgsConstructor
public class BookingTransitioner {

    private final BookingRepository bookingRepository;
    private final Clock clock;

    /** An expiry without a stated reason is the ordinary one: the payment window ran out. */
    @Transactional
    public Booking apply(Long bookingId, BookingStatus target) {
        return apply(bookingId, target, target == BookingStatus.EXPIRED ? REASON_PAYMENT_TIME : null);
    }

    public static final String REASON_PAYMENT_TIME = "PAYMENT_TIME_EXPIRED";
    public static final String REASON_FLIGHT_UNAVAILABLE = "FLIGHT_UNAVAILABLE";
    public static final String REASON_HOTEL_UNAVAILABLE = "HOTEL_UNAVAILABLE";

    @Transactional
    public Booking apply(Long bookingId, BookingStatus target, String reason) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        BookingStatus current = booking.getStatus();
        if (!current.canTransitionTo(target)) {
            throw new InvalidBookingStateException(
                    "Cannot change booking from " + current + " to " + target);
        }

        booking.setStatus(target);
        if (target == BookingStatus.EXPIRED) {
            booking.setStatusReason(reason);
        }
        if (target == BookingStatus.CANCELLED) {
            booking.setCancelledAt(Instant.now(clock));
        }
        return bookingRepository.save(booking);
    }
}
