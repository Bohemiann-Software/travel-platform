package com.travelplatform.service.gateway.model;

import com.travelplatform.exception.BadRequestException;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Provider-independent flight search request. Origin and destination are IATA
 * airport or city codes (for example IST, LHR, LON). A null returnDate means one-way.
 *
 * Passengers: adults, children (2-11, own seat) and infants (under 2, on an adult's lap,
 * no seat). Every infant needs an adult, and adults plus children may not exceed 9 seats.
 */
public record FlightSearchCriteria(
        String origin,
        String destination,
        LocalDate departureDate,
        LocalDate returnDate,
        int adults,
        int children,
        int infants,
        CabinClass cabinClass) {

    private static final Pattern IATA = Pattern.compile("[A-Z]{3}");
    /** Most seats (adults plus children) one search can ask for. */
    public static final int MAX_SEATS = 9;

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
        validatePassengers(adults, children, infants);
        if (cabinClass == null) {
            cabinClass = CabinClass.ECONOMY;
        }
    }

    /**
     * Checks a passenger mix: 1 to 9 adults, no negative counts, at most 9 seats (adults plus
     * children) and no more infants than adults. Used by the constructor and by callers that have
     * no route yet, such as the single-offer lookup.
     */
    public static void validatePassengers(int adults, int children, int infants) {
        if (adults < 1 || adults > MAX_SEATS) {
            throw new BadRequestException("Number of adults must be between 1 and " + MAX_SEATS);
        }
        if (children < 0 || infants < 0) {
            throw new BadRequestException("Number of children and infants must not be negative");
        }
        if (adults + children > MAX_SEATS) {
            throw new BadRequestException("Adults and children together must not exceed " + MAX_SEATS);
        }
        if (infants > adults) {
            throw new BadRequestException("Each infant needs an adult: infants must not exceed adults");
        }
    }

    /** Adults only, the common case. */
    public FlightSearchCriteria(String origin, String destination, LocalDate departureDate,
                                LocalDate returnDate, int adults, CabinClass cabinClass) {
        this(origin, destination, departureDate, returnDate, adults, 0, 0, cabinClass);
    }

    /** Everyone who travels, infants included. */
    public int passengerCount() {
        return adults + children + infants;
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
