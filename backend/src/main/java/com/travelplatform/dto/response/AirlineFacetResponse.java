package com.travelplatform.dto.response;

import java.math.BigDecimal;

/** One airline of the filter panel with the cheapest fare it has on this search. */
public record AirlineFacetResponse(String code, String name, int count, BigDecimal cheapestPricePerPassenger) {
}
