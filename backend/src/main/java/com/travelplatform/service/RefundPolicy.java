package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.Booking;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * Decides whether a paid booking may still be cancelled and how much of the payment goes back.
 * Hotels follow the terms of the room that was booked, flights those of the fare (stored by the server
 * when the booking was made); anything without terms may be cancelled until the day before it starts.
 */
@Component
@RequiredArgsConstructor
public class RefundPolicy {

    private final Clock clock;
    private final BookingProperties bookingProperties;

    /** @param paidAmount what the traveler paid for the booking */
    public RefundDecision assess(Booking booking, BigDecimal paidAmount) {
        return switch (booking.getItemType()) {
            case HOTEL -> hotel(booking, paidAmount);
            case FLIGHT -> flight(booking, paidAmount);
            default -> oneDayRule(booking, paidAmount);
        };
    }

    private RefundDecision hotel(Booking booking, BigDecimal paid) {
        Map<String, Object> snapshot = booking.getSnapshotDetails();
        if (snapshot != null) {
            Object refundable = snapshot.get("refundable");
            if (Boolean.FALSE.equals(refundable)) {
                return RefundDecision.refused();
            }
            Instant deadline = parseInstant(snapshot.get("freeCancellationUntil"));
            if (Boolean.TRUE.equals(refundable) && deadline != null) {
                return clock.instant().isAfter(deadline) ? RefundDecision.refused() : new RefundDecision(true, paid);
            }
        }
        return oneDayRule(booking, paid);
    }

    private RefundDecision flight(Booking booking, BigDecimal paid) {
        Map<String, Object> fare = booking.getFareConditions() == null ? Map.of() : booking.getFareConditions();
        Object allowed = fare.get("refundAllowed");
        if (Boolean.FALSE.equals(allowed)) {
            return RefundDecision.refused();
        }
        RefundDecision day = oneDayRule(booking, paid);
        if (!day.cancellable() || !Boolean.TRUE.equals(allowed)
                || !(fare.get("refundPenalty") instanceof Number penalty)) {
            return day;
        }
        // A number read back from JSON may be an Integer or a Double; the text keeps its exact value.
        return new RefundDecision(true, paid.subtract(new BigDecimal(penalty.toString())).max(BigDecimal.ZERO));
    }

    /** Cancellable while today (in the service time zone) is before the day the service starts. */
    private RefundDecision oneDayRule(Booking booking, BigDecimal paid) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(bookingProperties.getServiceZone())));
        LocalDate start = booking.getServiceStartDate();
        return start != null && today.isBefore(start) ? new RefundDecision(true, paid) : RefundDecision.refused();
    }

    private static Instant parseInstant(Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
