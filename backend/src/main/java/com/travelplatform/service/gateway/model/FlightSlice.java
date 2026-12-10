package com.travelplatform.service.gateway.model;

import java.time.Duration;
import java.util.List;

/**
 * One direction of a journey, made of one or more segments. A one-way trip has one
 * slice, a round trip has two (outbound and return). "Slice" and "segment" are the
 * terms the Duffel API uses: a segment is a single flight (one take-off and landing),
 * so a slice with a connection has two segments.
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
