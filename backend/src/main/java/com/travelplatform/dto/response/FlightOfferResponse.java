package com.travelplatform.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A flight offer as the screens need it. {@code source} names the data source
 * (duffel or mock): mock and sandbox data must be labelled as sample data in the UI.
 * {@code airlineName} and {@code airlineCode} are the carrier shown on the row, the marketing carrier of the
 * first outbound segment. {@code totalAmount} is for all passengers, {@code pricePerPassenger} (the total divided by everyone who
 * travels) is what the list shows. {@code passengerCount} is how many the offer was priced for, null if unknown.
 * An offer is only valid until {@code expiresAt}; the price is checked again before booking.
 */
public record FlightOfferResponse(
        String offerId,
        String source,
        String airlineName,
        String airlineCode,
        BigDecimal totalAmount,
        BigDecimal pricePerPassenger,
        String currency,
        Instant expiresAt,
        long totalDurationMinutes,
        int stops,
        List<FlightSliceResponse> slices,
        FlightConditionsResponse conditions,
        Integer passengerCount) {
}
