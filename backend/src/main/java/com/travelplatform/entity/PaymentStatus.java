package com.travelplatform.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle states of a payment and the transitions allowed between them
 * (glossary section 4.2).
 */
public enum PaymentStatus {
    PENDING,
    SUCCEEDED,
    FAILED,
    REFUND_PENDING,
    REFUNDED,
    REFUND_FAILED;

    /** Returns true if a payment in this status may move to {@code target}. */
    public boolean canTransitionTo(PaymentStatus target) {
        return allowedTargets().contains(target);
    }

    /** FAILED and REFUNDED allow no further transition. REFUND_FAILED is not final: an admin retries it. */
    public boolean isFinal() {
        return allowedTargets().isEmpty();
    }

    private Set<PaymentStatus> allowedTargets() {
        return switch (this) {
            case PENDING -> EnumSet.of(SUCCEEDED, FAILED);
            case SUCCEEDED -> EnumSet.of(REFUND_PENDING);
            case REFUND_PENDING -> EnumSet.of(REFUNDED, REFUND_FAILED);
            case REFUND_FAILED -> EnumSet.of(REFUND_PENDING);
            case FAILED, REFUNDED -> EnumSet.noneOf(PaymentStatus.class);
        };
    }
}
