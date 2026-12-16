package com.travelplatform.dto.response;

import com.travelplatform.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

/** A payment as returned by the API. The gateway token and ids are internal and never leave the server. */
public record PaymentResponse(Long id, Long bookingId, PaymentStatus status, BigDecimal amount, String currency,
                              Instant paidAt) {
}
