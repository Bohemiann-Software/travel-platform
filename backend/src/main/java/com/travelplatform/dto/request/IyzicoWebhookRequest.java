package com.travelplatform.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

/**
 * What iyzico posts to the webhook for a checkout form payment. Only these fields are read; they are the
 * ones the V3 signature covers. The body is never trusted for the outcome: it only tells us which checkout
 * to ask the gateway about.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record IyzicoWebhookRequest(
        String iyziEventType,
        String paymentId,
        @NotBlank String token,
        String paymentConversationId,
        String status) {
}
