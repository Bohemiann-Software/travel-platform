package com.travelplatform.dto.response;

import java.math.BigDecimal;

/**
 * What the fare allows, for the compare screen. A null Boolean means the provider did
 * not say; it is not the same as "not allowed". Penalties are in the offer currency.
 */
public record FlightConditionsResponse(
        int checkedBags,
        int carryOnBags,
        Boolean changeAllowed,
        BigDecimal changePenalty,
        Boolean refundAllowed,
        BigDecimal refundPenalty) {
}
