package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.service.FlightService;
import com.travelplatform.service.ShownPrices;
import lombok.RequiredArgsConstructor;
import com.travelplatform.dto.response.FlightSliceResponse;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * A flight costs what the provider says its offer costs. The same answer carries what the fare allows (refund,
 * change, bags), so the booking keeps those too and the provider is asked only once.
 */
@Component
@RequiredArgsConstructor
public class FlightPriceProvider implements PriceProvider {

    private static final int MAX_SEATS = 9;

    private final FlightService flightService;
    private final ShownPrices shownPrices;

    @Override
    public Set<BookingItemType> itemTypes() {
        return Set.of(BookingItemType.FLIGHT);
    }

    @Override
    public Quote quote(CreateBookingRequest request) {
        int adults = Math.max(1, Math.min(request.getTravelerCount(), MAX_SEATS));
        // the price on the screen, if this server showed it lately; otherwise the provider's price now
        FlightOfferResponse offer = shownPrices
                .flight(request.getExternalOfferId(), adults, request.getTotalAmount(), request.getCurrency())
                .orElseGet(() -> flightService.getOffer(request.getExternalOfferId(), adults, 0, 0));
        Integer pricedFor = offer.passengerCount();
        if (pricedFor != null && !pricedFor.equals(request.getTravelerCount())) {
            throw new InvalidBookingStateException("This offer is priced for " + pricedFor
                    + (pricedFor == 1 ? " traveller" : " travellers") + ". Search again for your group.");
        }
        if (!PriceCheck.sameCurrency(request, offer.currency())) {
            throw PriceCheck.otherCurrency(offer.currency());
        }
        requireTheFlightsDates(request, offer);
        return new Quote(offer.totalAmount(), offer.currency(), fareTerms(offer.conditions()), Map.of(),
                offer.expiresAt());
    }

    /**
     * The booking's dates decide until when it can be cancelled and refunded, so they have to be the flight's
     * own local dates, not whatever the request says.
     */
    private static void requireTheFlightsDates(CreateBookingRequest request, FlightOfferResponse offer) {
        List<FlightSliceResponse> slices = offer.slices();
        if (slices == null || slices.isEmpty() || slices.get(0).departingAtLocal() == null
                || slices.get(slices.size() - 1).arrivingAtLocal() == null) {
            return;
        }
        LocalDate departs = slices.get(0).departingAtLocal().toLocalDate();
        LocalDate arrives = slices.get(slices.size() - 1).arrivingAtLocal().toLocalDate();
        if (!departs.equals(request.getServiceStartDate()) || !arrives.equals(request.getServiceEndDate())) {
            throw new InvalidBookingStateException("This flight leaves on " + departs + " and lands on " + arrives
                    + ". Search again and choose it from the results.");
        }
    }

    private static Map<String, Object> fareTerms(FlightConditionsResponse conditions) {
        if (conditions == null) {
            return null;
        }
        Map<String, Object> terms = new LinkedHashMap<>();
        terms.put("checkedBags", conditions.checkedBags());
        terms.put("carryOnBags", conditions.carryOnBags());
        terms.put("changeAllowed", conditions.changeAllowed());
        terms.put("changePenalty", conditions.changePenalty());
        terms.put("refundAllowed", conditions.refundAllowed());
        terms.put("refundPenalty", conditions.refundPenalty());
        return terms;
    }
}
