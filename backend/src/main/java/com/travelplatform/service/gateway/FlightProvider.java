package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;

import java.util.List;
import java.util.Optional;

/**
 * Source of flight offers. Implementations: DuffelFlightProvider (live sandbox API)
 * and MockFlightProvider (sample data), selected with app.flights.provider.
 */
public interface FlightProvider {

    /**
     * Searches offers. Returns an empty list when nothing is found.
     *
     * @throws com.travelplatform.exception.BadRequestException if the provider rejects the search
     * @throws ProviderRateLimitException (a ProviderUnavailableException) if the provider rate limit is hit
     * @throws ProviderUnavailableException if the provider fails or times out
     */
    List<FlightOffer> search(FlightSearchCriteria criteria);

    /**
     * Fetches one offer to re-check its price and availability before booking.
     * Returns empty when the offer is unknown or no longer available.
     */
    Optional<FlightOffer> getOffer(String offerId);
}
