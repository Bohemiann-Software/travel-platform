package com.travelplatform.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Stored hotel details for a recommendation card. Room offers require dates and a separate availability check. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HotelRecommendationResponse(
        long id, String name, String source, String externalId, String city, String country,
        Short stars, Short priceLevel, String mainPhotoUrl, String thumbnailUrl, boolean personalised,
        @Schema(description = "Cosine similarity for personalised results only", minimum = "0", maximum = "1")
        Double score
) {}
