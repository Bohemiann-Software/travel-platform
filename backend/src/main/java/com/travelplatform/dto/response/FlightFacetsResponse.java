package com.travelplatform.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Numbers for the filter panel, counted over everything the provider returned for the
 * search (before the user's filters), so the counts do not shrink as filters are ticked.
 */
public record FlightFacetsResponse(
        int directCount,
        int oneStopCount,
        int twoOrMoreStopsCount,
        List<AirlineFacetResponse> airlines,
        BigDecimal minPrice,
        BigDecimal maxPrice) {
}
