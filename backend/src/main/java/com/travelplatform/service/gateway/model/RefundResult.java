package com.travelplatform.service.gateway.model;

/**
 * The gateway's answer to a refund. {@code success} is true only when the gateway reports the money as
 * given back; then {@code refundId} identifies the refund. A refusal carries the gateway's error.
 */
public record RefundResult(boolean success, String refundId, String errorCode, String errorMessage) {
}
