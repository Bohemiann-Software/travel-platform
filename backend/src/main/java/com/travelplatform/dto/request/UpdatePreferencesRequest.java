package com.travelplatform.dto.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.travelplatform.entity.TravelStyle;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record UpdatePreferencesRequest(
        @Schema(type = "integer", minimum = "1", maximum = "5")
        @Min(1) @Max(5) @Digits(integer = 1, fraction = 0) BigDecimal budgetLevel,
        TravelStyle travelStyle,
        List<@NotBlank @Size(max = 100) String> preferredCities,
        List<@NotBlank @Size(max = 40) String> preferredAmenities
) {
    // A misspelled field on a replacement request could otherwise erase existing choices.
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("Unknown preference field: " + field);
    }
}
