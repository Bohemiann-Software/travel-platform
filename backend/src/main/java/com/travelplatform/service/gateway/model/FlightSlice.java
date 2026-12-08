package com.travelplatform.service.gateway.model;

import java.time.Duration;
import java.util.List;

/**
 * One direction of a journey (outbound or return) made of one or more segments.
 */
public record FlightSlice(
        String originCode,
        String destinationCode,
        Duration duration,
        List<FlightSegment> segments) {

    public int stops() {
        return Math.max(0, segments.size() - 1);
    }
}
