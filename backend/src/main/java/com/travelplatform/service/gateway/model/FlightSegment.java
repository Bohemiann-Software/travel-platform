package com.travelplatform.service.gateway.model;

import java.time.Instant;

/**
 * One flight leg. Times are stored in UTC (glossary rule); the airport time zones
 * are kept so the UI can show local airport time.
 */
public record FlightSegment(
        String originCode,
        String originTimeZone,
        String destinationCode,
        String destinationTimeZone,
        Instant departingAt,
        Instant arrivingAt,
        String carrierName,
        String carrierCode,
        String flightNumber,
        String aircraft) {
}
