package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.exception.InvalidBookingStateException;

import java.math.BigDecimal;

/** The price on the traveler's screen must be the one the server finds: nobody pays an amount they did not see. */
final class PriceCheck {

    private PriceCheck() {
    }

    static boolean matches(CreateBookingRequest request, BigDecimal amount, String currency) {
        return amount.compareTo(request.getTotalAmount()) == 0 && currency.equalsIgnoreCase(request.getCurrency());
    }

    static InvalidBookingStateException changed(BigDecimal amount, String currency) {
        return new InvalidBookingStateException("The price has changed: it is now " + amount.toPlainString() + " "
                + currency + ". Search again to book at this price.");
    }
}
