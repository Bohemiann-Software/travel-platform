package com.travelplatform.service;

import java.math.BigDecimal;

/**
 * Whether a paid booking may be cancelled, and how much of the payment goes back. A cancellable booking can
 * still refund nothing, when a fare penalty is as large as the payment.
 */
public record RefundDecision(boolean cancellable, BigDecimal refundAmount) {

    public static RefundDecision refused() {
        return new RefundDecision(false, BigDecimal.ZERO);
    }
}
