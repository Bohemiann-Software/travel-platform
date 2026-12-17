package com.travelplatform.dto.response;

import com.travelplatform.entity.TravelStyle;

import java.util.List;

public record UserPreferenceResponse(
        Short budgetLevel,
        TravelStyle travelStyle,
        List<String> preferredCities,
        List<String> preferredAmenities
) {}
