package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class TripDayResponse {

    private Long id;
    private Short dayNumber;
    private LocalDate dayDate;
    private List<ItineraryItemResponse> items;
}
