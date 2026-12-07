package com.travelplatform.service.pricing;

import java.math.BigDecimal;

/** The price of a booking as the server decided it. */
public record Quote(BigDecimal totalAmount, String currency) {
}
