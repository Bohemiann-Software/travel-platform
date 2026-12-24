package com.travelplatform;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.service.pricing.BookingPriceResolver;
import com.travelplatform.service.pricing.Quote;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** For integration tests whose offers no provider knows: the price is the one in the request. */
public final class TrustedPrices {

    private TrustedPrices() {
    }

    public static void stub(BookingPriceResolver resolver) {
        when(resolver.quote(any())).thenAnswer(invocation -> {
            CreateBookingRequest request = invocation.getArgument(0);
            return new Quote(request.getTotalAmount(), request.getCurrency());
        });
    }
}
