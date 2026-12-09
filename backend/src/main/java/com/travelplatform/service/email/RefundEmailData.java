package com.travelplatform.service.email;

import com.travelplatform.entity.EmailAddress;

import java.math.BigDecimal;

/**
 * What the refund email needs. The payment module fills it when the refund result is known.
 *
 * @param succeeded true for {@code REFUNDED}, false for {@code REFUND_FAILED}
 */
public record RefundEmailData(
        Long bookingId,
        String bookingNumber,
        Long userId,
        EmailAddress recipientEmail,
        String firstName,
        BigDecimal amount,
        String currency,
        boolean succeeded) {
}
