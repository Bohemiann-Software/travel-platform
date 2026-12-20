package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.service.gateway.FlightProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Asks the provider whether what a waiting booking holds can still be had, right before it is paid.
 * A flight offer that the provider no longer knows is gone. Stays are not re-checked yet: the answer is
 * always "still available" for them.
 */
@Slf4j
@Component
public class BookingAvailabilityChecker {

    private final ObjectProvider<FlightProvider> flightProvider;

    public BookingAvailabilityChecker(ObjectProvider<FlightProvider> flightProvider) {
        this.flightProvider = flightProvider;
    }

    /** The reason (a BookingTransitioner constant) when the booking can no longer be paid, else empty. */
    public Optional<String> unavailableReason(Booking booking) {
        if (booking.getItemType() != BookingItemType.FLIGHT || booking.getExternalOfferId() == null) {
            return Optional.empty();
        }
        FlightProvider provider = flightProvider.getIfUnique();
        if (provider == null) {
            return Optional.empty();
        }
        try {
            return provider.getOffer(booking.getExternalOfferId()).isPresent()
                    ? Optional.empty()
                    : Optional.of(BookingTransitioner.REASON_FLIGHT_UNAVAILABLE);
        } catch (RuntimeException e) {
            // the provider could not answer: do not close a booking on a guess
            log.warn("Could not re-check flight offer of booking {}: {}", booking.getId(), e.getMessage());
            return Optional.empty();
        }
    }
}
