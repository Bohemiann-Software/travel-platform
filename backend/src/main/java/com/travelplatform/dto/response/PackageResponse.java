package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
public class PackageResponse {

    private Long id;
    private String title;
    private String destination;
    private String description;
    private Short durationDays;
    private BigDecimal pricePerPerson;
    private String currency;
    private String flightOrigin;
    private String flightDestination;
    private String airline;
    private List<Hotel> hotels;
    private List<Activity> activities;

    @Getter
    @Builder
    public static class Hotel {
        private Long hotelId;
        private Short nights;
    }

    @Getter
    @Builder
    public static class Activity {
        private Long activityId;
        private Short dayNumber;
    }
}
