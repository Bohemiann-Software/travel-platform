package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;

/**
 * What the fare allows, as far as the provider tells us (compare screen: cabin bag,
 * checked bag, changes). A {@code null} Boolean means the provider did not say, which
 * is not the same as "not allowed". Penalties are in the offer currency; a penalty of
 * zero means free of charge and {@code null} means no amount was given.
 *
 * @param checkedBags    checked bags included per passenger on every segment (the lowest value)
 * @param carryOnBags    carry-on bags included per passenger on every segment (the lowest value)
 */
public record FlightConditions(
        int checkedBags,
        int carryOnBags,
        Boolean changeAllowed,
        BigDecimal changePenalty,
        Boolean refundAllowed,
        BigDecimal refundPenalty) {

    /** Used when a provider gives no fare conditions at all. */
    public static FlightConditions unknown() {
        return new FlightConditions(0, 0, null, null, null, null);
    }
}
