package com.travelplatform.service.gateway.model;

/** An opened checkout: the traveler is sent to {@code paymentPageUrl}; {@code token} identifies it later. */
public record CheckoutSession(String token, String paymentPageUrl) {
}
