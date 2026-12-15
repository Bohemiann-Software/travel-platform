package com.travelplatform.dto.response;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * One non-stop leg. The UTC instants are what we store and compare (glossary: times
 * in UTC); the local times are what the screen shows, in the time zone of each airport.
 */
public record FlightSegmentResponse(
        String originCode,
        String originTimeZone,
        String destinationCode,
        String destinationTimeZone,
        Instant departingAt,
        Instant arrivingAt,
        LocalDateTime departingAtLocal,
        LocalDateTime arrivingAtLocal,
        String carrierName,
        String carrierCode,
        String flightNumber,
        String aircraft) {
}
