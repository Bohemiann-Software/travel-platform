package com.travelplatform.entity;

/**
 * Lifecycle of a review (glossary section 4.4). The only transition is
 * PUBLISHED to DELETED, done by an administrator; a deleted review is never
 * restored.
 */
public enum ReviewStatus {
    PUBLISHED,
    DELETED
}
