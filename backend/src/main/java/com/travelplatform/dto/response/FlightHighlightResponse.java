package com.travelplatform.dto.response;

import java.math.BigDecimal;

/** The result a tab of the results screen points at: its price and travel time. */
public record FlightHighlightResponse(String offerId, BigDecimal pricePerPassenger, long durationMinutes) {
}
