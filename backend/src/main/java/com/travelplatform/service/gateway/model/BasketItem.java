package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;

/** One line of a checkout. The id is the booking's, so the gateway's answer can be told apart by booking. */
public record BasketItem(String id, String name, BigDecimal price) {
}
