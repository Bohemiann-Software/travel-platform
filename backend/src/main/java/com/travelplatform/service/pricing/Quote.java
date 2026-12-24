package com.travelplatform.service.pricing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * The price of a booking as the server decided it, with the terms that came with it.
 *
 * @param fareConditions what a flight fare allows, null for other items
 * @param snapshotTerms  values the booking's snapshot must carry whatever the client sent
 * @param heldUntil      until when the provider holds this price, null when it does not say
 */
public record Quote(BigDecimal totalAmount, String currency,
                    Map<String, Object> fareConditions, Map<String, Object> snapshotTerms, Instant heldUntil) {

    public Quote(BigDecimal totalAmount, String currency,
                 Map<String, Object> fareConditions, Map<String, Object> snapshotTerms) {
        this(totalAmount, currency, fareConditions, snapshotTerms, null);
    }

    public Quote(BigDecimal totalAmount, String currency) {
        this(totalAmount, currency, null, Map.of());
    }
}
