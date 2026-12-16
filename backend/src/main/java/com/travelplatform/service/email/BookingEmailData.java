package com.travelplatform.service.email;

import com.travelplatform.entity.EmailAddress;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What the booking confirmation and cancellation emails need. The booking module fills it from its booking
 * (price snapshot) and the user's name and email.
 *
 * @param itemTitle a short description of the booked flight, hotel or package, e.g. "Hotel Roma, Rome"
 */
public record BookingEmailData(
        Long bookingId,
        String bookingNumber,
        Long userId,
        EmailAddress recipientEmail,
        String firstName,
        String itemTitle,
        LocalDate serviceStartDate,
        LocalDate serviceEndDate,
        int travelerCount,
        BigDecimal totalAmount,
        String currency) {
}
