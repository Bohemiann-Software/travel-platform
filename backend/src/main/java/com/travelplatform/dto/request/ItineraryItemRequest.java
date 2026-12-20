package com.travelplatform.dto.request;

import com.travelplatform.entity.enums.ItineraryItemType;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
public class ItineraryItemRequest {

    private ItineraryItemType itemType;

    @Positive
    private Long bookingId;

    @Positive
    private Long hotelId;

    @Positive
    private Long activityId;

    @Size(max = 255)
    private String title;

    private LocalTime startTime;

    private String notes;

    /** Kept as it is when absent on an update. */
    private String bookingDraft;
}
