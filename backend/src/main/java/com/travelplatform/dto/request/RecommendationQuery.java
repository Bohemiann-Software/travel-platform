package com.travelplatform.dto.request;

import com.travelplatform.service.recommendation.Recommender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RecommendationQuery {
    @Schema(description = "Maximum number of recommendations", defaultValue = "" + Recommender.DEFAULT_LIMIT)
    @Min(1)
    @Max(50)
    private int limit = Recommender.DEFAULT_LIMIT;
}
