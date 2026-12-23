package com.travelplatform.dto.request;

import com.travelplatform.entity.PackageCostSnapshot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class PackageRequest {

    @NotBlank
    @Size(max = 160)
    private String title;

    @NotBlank
    @Size(max = 120)
    private String destination;

    private String description;

    @Size(max = 500)
    @Pattern(regexp = "^(https?://|/uploads/)\\S+$",
            message = "The picture must be an uploaded picture or an http(s) address")
    private String coverImageUrl;

    @NotNull
    @Min(1)
    private Short durationDays;

    @NotNull
    @DecimalMin(value = "0.01")
    @Digits(integer = 8, fraction = 2)
    private BigDecimal pricePerPerson;

    @DecimalMin(value = "0.01")
    @Digits(integer = 10, fraction = 2)
    private BigDecimal doublePriceTotal;

    @Valid
    private PackageCostSnapshot componentCosts;

    @NotBlank
    @Pattern(regexp = "[A-Z]{3}", message = "Currency must be a 3-letter uppercase code")
    private String currency;

    @Size(max = 120)
    private String flightOrigin;

    @Size(max = 120)
    private String flightDestination;

    @Size(max = 120)
    private String airline;

    @NotEmpty
    @Valid
    private List<DepartureRequest> departures;

    @Valid
    private List<FlightRequest> flights;

    @Valid
    private List<StartingOptionRequest> startingOptions;

    @Valid
    private List<HotelRequest> hotels;

    @Valid
    private List<ActivityRequest> activities;

    @Valid
    private List<DayRequest> days;

    /** Show the package on the opening page. */
    private Boolean featured;

    @Min(1)
    @jakarta.validation.constraints.Max(90)
    private Short discountPercent;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class HotelRequest {

        @NotNull
        @Positive
        private Long hotelId;

        @NotNull
        @Min(1)
        private Short nights;

        @Min(0)
        private Integer displayOrder;

        @DecimalMin("-90.0")
        @DecimalMax("90.0")
        private Double latitude;

        @DecimalMin("-180.0")
        @DecimalMax("180.0")
        private Double longitude;

        /** Optional time of day, "HH:mm". */
        private LocalTime startTime;

        @Size(max = 4000)
        private String description;

        @Size(max = 12)
        private List<@Size(max = 500) @Pattern(regexp = "^(https?://|/uploads/)\\S+$") String> photoUrls;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class FlightRequest {

        @Positive
        private Long flightId;

        @Size(max = 120)
        private String origin;

        @Size(max = 120)
        private String destination;

        @Size(max = 120)
        private String airline;

        @Size(max = 30)
        private String source;

        @Size(max = 255)
        private String offerId;

        @Size(max = 255)
        private String flightNumber;

        @Size(max = 40)
        private String departureAt;

        @Size(max = 40)
        private String arrivalAt;

        @Min(0)
        private Integer durationMinutes;

        @Min(0)
        private Integer stops;

        @Min(0)
        private Integer displayOrder;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ActivityRequest {

        @NotNull
        @Positive
        private Long activityId;

        @NotNull
        @Min(1)
        private Short dayNumber;

        @Min(0)
        private Integer displayOrder;

        @DecimalMin("-90.0")
        @DecimalMax("90.0")
        private Double latitude;

        @DecimalMin("-180.0")
        @DecimalMax("180.0")
        private Double longitude;

        /** Optional time of day, "HH:mm". */
        private LocalTime startTime;

        @Size(max = 4000)
        private String description;

        @Size(max = 12)
        private List<@Size(max = 500) @Pattern(regexp = "^(https?://|/uploads/)\\S+$") String> photoUrls;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DayRequest {

        @NotNull
        @Min(1)
        private Short dayNumber;

        @Size(max = 160)
        private String title;

        @Size(max = 4000)
        private String body;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DepartureRequest {

        @NotNull
        private LocalDate departureDate;

        @NotNull
        @Min(1)
        private Integer capacity;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class StartingOptionRequest {
        @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private String key;
        @NotNull
        private LocalDate departureDate;
        @NotNull
        @Min(1)
        private Integer capacity;
        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 8, fraction = 2)
        private BigDecimal pricePerPerson;
        @DecimalMin("0.01")
        @Digits(integer = 10, fraction = 2)
        private BigDecimal doublePriceTotal;
        @NotNull
        @Valid
        private FlightRequest flight;
        @Valid
        private FlightRequest returnFlight;
    }
}
