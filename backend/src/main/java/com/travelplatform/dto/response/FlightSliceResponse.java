package com.travelplatform.dto.response;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One direction of the journey: the outbound flight or, on a round trip, the return.
 * {@code stopAirports} lists the airports of the connections in order, empty when direct.
 */
public record FlightSliceResponse(
        String originCode,
        String destinationCode,
        Instant departingAt,
        Instant arrivingAt,
        LocalDateTime departingAtLocal,
        LocalDateTime arrivingAtLocal,
        long durationMinutes,
        int stops,
        List<String> stopAirports,
        List<FlightSegmentResponse> segments) {
}
