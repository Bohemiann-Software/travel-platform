package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;
import java.util.Map;

/**
 * The gateway's verified answer for a checkout. {@code success} is true only when the gateway reports
 * the payment itself as successful. {@code fraudStatus}: 1 approved, 0 under review, -1 rejected.
 */
public record CheckoutResult(boolean success, String paymentId, String conversationId, BigDecimal paidPrice,
                             String currency, Integer fraudStatus, Map<String, String> transactionIdsByItem,
                             String errorCode, String errorMessage) {
}
