package com.travelplatform.entity;

/**
 * Delivery status of an email notification (glossary v1.1, FR-54).
 * Emails are sent synchronously (ER v1.3 decision 21), so only {@code SENT} and {@code FAILED} are written;
 * {@code QUEUED} stays allowed for a possible asynchronous sender later.
 */
public enum EmailStatus {
    QUEUED,
    SENT,
    FAILED
}
