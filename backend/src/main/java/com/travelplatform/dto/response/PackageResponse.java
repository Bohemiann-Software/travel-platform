package com.travelplatform.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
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
    private List<Flight> flights;
    private List<Departure> departures;
    private RatingResponse ourRating;
    private List<Hotel> hotels;
    private List<Activity> activities;

    @Getter
    @Builder
    public static class Hotel {
        private Long hotelId;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String name;
        private Short nights;
        private Integer displayOrder;
    }

    @Getter
    @Builder
    public static class Flight {
        private Long flightId;
        private String source;
        private String offerId;
        private String origin;
        private String destination;
        private String airline;
        private String flightNumber;
        private String departureAt;
        private String arrivalAt;
        private Integer durationMinutes;
        private Integer stops;
        private Integer displayOrder;
    }

    @Getter
    @Builder
    public static class Activity {
        private Long activityId;
        private String name;
        private String city;
        private String description;
        private Short dayNumber;
        private Integer durationMinutes;
        private BigDecimal price;
        private String currency;
        private Integer displayOrder;
    }

    @Getter
    @Builder
    public static class Departure {
        private LocalDate departureDate;
        private Integer capacity;
        /** Seats still free; only filled in on the detail of one package. */
        @Setter
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Integer remainingCapacity;
    }
}
