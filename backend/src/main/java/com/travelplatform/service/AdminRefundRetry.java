package com.travelplatform.service;

/**
 * Implemented by the payment module when its gateway retry workflow is available.
 * The payment service must atomically claim a REFUND_FAILED attempt and arrange
 * the gateway request with its own idempotency and transaction handling.
 */
public interface AdminRefundRetry {
    void retry(long paymentId);
}
