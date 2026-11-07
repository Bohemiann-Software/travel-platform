package com.travelplatform.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle states of a booking and the transitions allowed between them
 * (glossary section 4.1).
 */
public enum BookingStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    /** Returns true if a booking in this status may move to {@code target}. */
    public boolean canTransitionTo(BookingStatus target) {
        return allowedTargets().contains(target);
    }

    /** CANCELLED, EXPIRED and COMPLETED allow no further transition. */
    public boolean isFinal() {
        return allowedTargets().isEmpty();
    }

    private Set<BookingStatus> allowedTargets() {
        return switch (this) {
            case PENDING_PAYMENT -> EnumSet.of(CONFIRMED, CANCELLED, EXPIRED);
            case CONFIRMED -> EnumSet.of(COMPLETED, CANCELLED);
            case COMPLETED, CANCELLED, EXPIRED -> EnumSet.noneOf(BookingStatus.class);
        };
    }
}
