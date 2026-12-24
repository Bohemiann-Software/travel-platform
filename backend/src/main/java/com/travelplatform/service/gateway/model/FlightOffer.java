package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Normalized flight offer shared by all modules. The provider field names the data
 * source ("duffel" or "mock"); the UI must label mock and sandbox data as sample data.
 * An offer is only valid until expiresAt, so it must be re-validated before booking.
 */
public record FlightOffer(
        String offerId,
        String provider,
        String airlineName,
        String airlineCode,
        BigDecimal totalAmount,
        BigDecimal baseAmount,
        BigDecimal taxAmount,
        String currency,
        Instant expiresAt,
        List<FlightSlice> slices,
        FlightConditions conditions,
        /** How many travellers the price is for; null when the source does not say. */
        Integer passengerCount) {

    /** The same offer from a source whose prices are not for a certain number of travellers. */
    public FlightOffer withoutPassengerCount() {
        return new FlightOffer(offerId, provider, airlineName, airlineCode, totalAmount, baseAmount, taxAmount,
                currency, expiresAt, slices, conditions, null);
    }
}
