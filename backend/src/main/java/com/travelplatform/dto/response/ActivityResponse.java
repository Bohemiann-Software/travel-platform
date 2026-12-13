package com.travelplatform.dto.response;

import java.math.BigDecimal;

public record ActivityResponse(long id, String name, String city, String description,
                               int durationMinutes, BigDecimal price, String currency, boolean active) {}
