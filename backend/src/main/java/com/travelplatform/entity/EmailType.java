package com.travelplatform.entity;

/** The six transactional email types (glossary v1.1, FR-51 to FR-53). */
public enum EmailType {
    REGISTRATION,
    PASSWORD_RESET,
    BOOKING_CONFIRMATION,
    PAYMENT_RECEIPT,
    CANCELLATION,
    REFUND
}
