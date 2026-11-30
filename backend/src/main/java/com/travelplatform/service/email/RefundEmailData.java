package com.travelplatform.service.email;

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
        String recipientEmail,
        String firstName,
        BigDecimal amount,
        String currency,
        boolean succeeded) {
}
