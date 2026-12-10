package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;

import java.util.Set;

/**
 * Says what a booking costs. The flight, hotel and package modules each plug in here, so the booking
 * code does not depend on how any of them finds its prices.
 */
public interface PriceProvider {

    /** The item types this provider prices. Each type must have exactly one provider. */
    Set<BookingItemType> itemTypes();

    Quote quote(CreateBookingRequest request);
}
