package com.travelplatform.service.gateway.model;

import com.travelplatform.exception.BadRequestException;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Provider-independent flight search request. Origin and destination are IATA
 * airport or city codes (for example IST, LHR, LON). A null returnDate means one-way.
 */
public record FlightSearchCriteria(
        String origin,
        String destination,
        LocalDate departureDate,
        LocalDate returnDate,
        int adults,
        CabinClass cabinClass) {

    private static final Pattern IATA = Pattern.compile("[A-Z]{3}");
    private static final int MAX_ADULTS = 9;

    public FlightSearchCriteria {
        origin = normalizeIata(origin, "origin");
        destination = normalizeIata(destination, "destination");
        if (origin.equals(destination)) {
            throw new BadRequestException("Origin and destination must be different");
        }
        if (departureDate == null) {
            throw new BadRequestException("Departure date is required");
        }
        if (returnDate != null && returnDate.isBefore(departureDate)) {
            throw new BadRequestException("Return date must not be before the departure date");
        }
        if (adults < 1 || adults > MAX_ADULTS) {
            throw new BadRequestException("Number of adults must be between 1 and " + MAX_ADULTS);
        }
        if (cabinClass == null) {
            cabinClass = CabinClass.ECONOMY;
        }
    }

    public boolean isRoundTrip() {
        return returnDate != null;
    }

    private static String normalizeIata(String code, String field) {
        String normalized = code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);
        if (!IATA.matcher(normalized).matches()) {
            throw new BadRequestException("Invalid " + field + " code, expected a 3-letter IATA code");
        }
        return normalized;
    }
}
