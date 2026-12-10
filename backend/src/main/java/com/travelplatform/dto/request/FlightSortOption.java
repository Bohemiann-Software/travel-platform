package com.travelplatform.dto.request;

/**
 * Sort orders of the flight search (FR-08). The three tabs of the results screen
 * are PRICE_ASC ("Cheapest"), DURATION_ASC ("Fastest") and BEST_VALUE.
 */
public enum FlightSortOption {
    PRICE_ASC,
    DURATION_ASC,
    DEPARTURE_ASC,
    /** Price and travel time weighed equally, each scaled between the best and worst result. */
    BEST_VALUE
}
