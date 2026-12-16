package com.travelplatform.mapper;

import com.travelplatform.dto.request.ActivityRequest;
import com.travelplatform.dto.response.ActivityResponse;
import com.travelplatform.entity.Activity;
import org.springframework.stereotype.Component;

@Component
public class ActivityMapper {
    public void apply(ActivityRequest input, Activity activity) {
        activity.setName(input.name().strip());
        activity.setCity(input.city().strip());
        activity.setDescription(input.description());
        activity.setDurationMinutes(input.durationMinutes());
        activity.setPrice(input.price());
        activity.setCurrency(input.currency());
    }

    public ActivityResponse toResponse(Activity a) {
        return new ActivityResponse(a.getId(), a.getName(), a.getCity(), a.getDescription(),
                a.getDurationMinutes(), a.getPrice(), a.getCurrency(), a.isActive());
    }
}
