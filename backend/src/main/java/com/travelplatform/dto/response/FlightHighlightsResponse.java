package com.travelplatform.dto.response;

/** Cheapest, fastest and best-value result of the filtered list; each is null when nothing matches. */
public record FlightHighlightsResponse(
        FlightHighlightResponse cheapest,
        FlightHighlightResponse fastest,
        FlightHighlightResponse bestValue) {
}
