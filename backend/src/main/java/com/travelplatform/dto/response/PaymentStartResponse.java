package com.travelplatform.dto.response;

import com.travelplatform.entity.PaymentStatus;

/** Answer to "pay this booking": the payment that was opened and the gateway page the traveler goes to. */
public record PaymentStartResponse(Long paymentId, PaymentStatus status, String paymentPageUrl) {
}
