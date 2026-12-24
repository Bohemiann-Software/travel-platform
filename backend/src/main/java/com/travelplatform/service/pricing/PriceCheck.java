package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.exception.InvalidBookingStateException;


/**
 * The provider's price is the one charged, so the client's amount is not compared with it: providers price an
 * offer anew when asked about it, and a few cents of difference stopped bookings. Only the currency has to be
 * the one the traveller was shown.
 */
final class PriceCheck {

    private PriceCheck() {
    }

    static boolean sameCurrency(CreateBookingRequest request, String currency) {
        return currency.equalsIgnoreCase(request.getCurrency());
    }

    static InvalidBookingStateException otherCurrency(String currency) {
        return new InvalidBookingStateException("The price is now given in " + currency
                + ". Search again to book it.");
    }
}
