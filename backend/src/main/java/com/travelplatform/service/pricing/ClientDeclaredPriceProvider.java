package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;

/**
 * TEMPORARY AND NOT SAFE FOR PAYMENTS: believes the price the client sent, so a client can choose what to pay.
 * It stands in until the flight, hotel and package modules have their own {@link PriceProvider}. Each time one
 * is added, remove its item type here; delete this class before real payments are taken.
 */
@Component
public class ClientDeclaredPriceProvider implements PriceProvider {

    @Override
    public Set<BookingItemType> itemTypes() {
        return EnumSet.complementOf(EnumSet.of(BookingItemType.PACKAGE));
    }

    @Override
    public Quote quote(CreateBookingRequest request) {
        return new Quote(request.getTotalAmount(), request.getCurrency());
    }
}
