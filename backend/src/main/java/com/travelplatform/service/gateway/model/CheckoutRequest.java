package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the gateway needs to open a checkout page for one booking.
 * {@code conversationId} is the booking number: the gateway sends it back so we can match the result.
 */
public record CheckoutRequest(String conversationId, String currency, String callbackUrl, String basketId,
                              List<BasketItem> items, BuyerInfo buyer) {

    /** What the traveler pays: the sum of the lines. */
    public BigDecimal price() {
        return items.stream().map(BasketItem::price).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
