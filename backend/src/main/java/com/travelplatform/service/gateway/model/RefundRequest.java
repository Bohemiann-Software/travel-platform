package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;

/**
 * What the gateway needs to give one payment back. {@code conversationId} is the booking number,
 * {@code paymentTransactionId} the gateway's id of the paid item (stored when the payment succeeded).
 */
public record RefundRequest(String conversationId, String paymentTransactionId, BigDecimal amount,
                            String currency) {
}
