package com.travelplatform.mapper;

import com.travelplatform.dto.response.UserPreferenceResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.UserPreference;
import org.springframework.stereotype.Component;

@Component
public class UserPreferenceMapper {
    public UserPreferenceResponse toResponse(UserPreference preference) {
        return new UserPreferenceResponse(
                preference.getBudgetLevel(),
                preference.getTravelStyle(),
                preference.getPreferredCities().stream().sorted().toList(),
                preference.getPreferredAmenities().stream().map(Amenity::getCode).sorted().toList());
    }
}
