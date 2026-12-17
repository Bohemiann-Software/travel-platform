package com.travelplatform.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PackageRecommendationResponse(
        long id, String title, String destination, int durationDays, BigDecimal pricePerPerson,
        String currency, boolean personalised,
        @Schema(description = "Cosine similarity for personalised results only", minimum = "0", maximum = "1")
        Double score
) {}
