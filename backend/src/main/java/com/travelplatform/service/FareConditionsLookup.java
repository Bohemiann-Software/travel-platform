package com.travelplatform.service;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.entity.BookingItemType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads what a flight fare allows (refund, change, bags) from the provider when a flight is booked, so the
 * booking keeps it. The values come from the server side, not from the request: a traveler must not be able
 * to send a "refundable" fare of their own. If the offer cannot be read, the booking is still made without them.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FareConditionsLookup {

    private static final int MAX_SEATS = 9;

    private final FlightService flightService;

    /** The fare conditions of a flight booking, or null for other items and when the provider cannot say. */
    public Map<String, Object> forBooking(CreateBookingRequest request) {
        if (request.getItemType() != BookingItemType.FLIGHT
                || request.getExternalOfferId() == null || request.getExternalOfferId().isBlank()) {
            return null;
        }
        try {
            int adults = Math.max(1, Math.min(request.getTravelerCount(), MAX_SEATS));
            FlightConditionsResponse conditions =
                    flightService.getOffer(request.getExternalOfferId(), adults, 0, 0).conditions();
            return conditions == null ? null : toMap(conditions);
        } catch (RuntimeException e) {
            log.warn("Could not read the fare conditions of offer {}: {}", request.getExternalOfferId(), e.getMessage());
            return null;
        }
    }

    static Map<String, Object> toMap(FlightConditionsResponse conditions) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("checkedBags", conditions.checkedBags());
        map.put("carryOnBags", conditions.carryOnBags());
        map.put("changeAllowed", conditions.changeAllowed());
        map.put("changePenalty", conditions.changePenalty());
        map.put("refundAllowed", conditions.refundAllowed());
        map.put("refundPenalty", conditions.refundPenalty());
        return map;
    }
}
