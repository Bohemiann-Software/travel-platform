package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;

/**
 * What the gateway needs to open a checkout page for one booking.
 * {@code conversationId} is the booking number: the gateway sends it back so we can match the result.
 */
public record CheckoutRequest(String conversationId, BigDecimal price, String currency, String callbackUrl,
                              String basketItemId, String basketItemName, BuyerInfo buyer) {
}
