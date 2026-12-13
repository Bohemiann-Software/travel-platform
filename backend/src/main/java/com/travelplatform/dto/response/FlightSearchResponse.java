package com.travelplatform.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * A page of flight search results ("24 of 38 flights").
 *
 * {@code fallbackData} is true when the provider could not answer and the page was served
 * from sample data (FR-11, NFR-08), so the screen can show its "live prices are unavailable"
 * banner. {@code fetchedAt} is when the offers were obtained, which the banner quotes.
 */
public record FlightSearchResponse(
        List<FlightOfferResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long totalUnfiltered,
        String currency,
        String dataSource,
        boolean fallbackData,
        Instant fetchedAt,
        FlightHighlightsResponse highlights,
        FlightFacetsResponse facets) {
}
