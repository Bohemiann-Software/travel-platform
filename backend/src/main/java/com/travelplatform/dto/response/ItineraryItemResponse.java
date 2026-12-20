package com.travelplatform.dto.response;

import com.travelplatform.entity.enums.ItineraryItemType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalTime;

@Getter
@Builder
public class ItineraryItemResponse {

    private Long id;
    private ItineraryItemType itemType;
    private Long bookingId;
    private Long hotelId;
    private Long activityId;
    private String title;
    private LocalTime startTime;
    private String notes;
    private String bookingDraft;
    private Short position;
}
