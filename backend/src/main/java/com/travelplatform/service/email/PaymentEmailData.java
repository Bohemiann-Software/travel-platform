package com.travelplatform.service.email;

import com.travelplatform.entity.EmailAddress;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What the payment receipt needs. The payment module fills it when a payment becomes {@code SUCCEEDED}.
 *
 * @param paymentReference the gateway's payment id shown to the traveler (for iyzico: {@code paymentId})
 */
public record PaymentEmailData(
        Long bookingId,
        String bookingNumber,
        Long userId,
        EmailAddress recipientEmail,
        String firstName,
        String itemTitle,
        BigDecimal amount,
        String currency,
        Instant paidAt,
        String paymentReference) {
}
