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
    private String coverImageUrl;
    private Short durationDays;
    /** What one traveller pays (the discount is already taken off). */
    private BigDecimal pricePerPerson;
    private BigDecimal doublePriceTotal;
    private BigDecimal originalDoublePriceTotal;
    /** The price before the discount; only given when the package has a discount. */
    private BigDecimal originalPricePerPerson;
    private String currency;
    private String flightOrigin;
    /** Two-letter code of the country the first flight starts in, when its airport is known. */
    private String originCountryCode;
    private String flightDestination;
    private String airline;
    private List<Flight> flights;
    @lombok.Setter
    private List<Departure> departures;
    @lombok.Setter
    private List<StartingOption> startingOptions;
    private RatingResponse ourRating;
    private List<Hotel> hotels;
    private List<Activity> activities;
    private List<Day> days;
    private boolean featured;
    private Short discountPercent;

    @Getter
    @Builder
    public static class Hotel {
        private Long hotelId;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String name;
        private Short nights;
        private Integer displayOrder;

        private Double latitude;
        private Double longitude;
        /** "HH:mm", or null when the stop has no time. */
        private String startTime;
        /** What the admin wrote about this stay in this package. */
        private String description;
        private List<String> photoUrls;
        /** Where the hotel's own page is: its provider and the provider's id, when the hotel is known. */
        private String source;
        private String externalId;
        private String city;
        private String countryCode;
        private String address;
        private Short stars;
        private String mainPhotoUrl;
    }

    @Getter
    @Builder
    public static class Day {
        private Short dayNumber;
        private String title;
        private String body;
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

        private Double latitude;
        private Double longitude;
        /** "HH:mm", or null when the stop has no time. */
        private String startTime;
        private List<String> photoUrls;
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

    @Getter
    @Builder
    public static class StartingOption {
        private String key;
        private String countryCode;
        private LocalDate departureDate;
        private Integer capacity;
        private BigDecimal pricePerPerson;
        private BigDecimal doublePriceTotal;
        private BigDecimal originalDoublePriceTotal;
        private BigDecimal originalPricePerPerson;
        private Flight flight;
        private Flight returnFlight;
        @Setter
        private Integer remainingCapacity;
    }
}
