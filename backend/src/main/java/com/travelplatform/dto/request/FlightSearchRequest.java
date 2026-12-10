package com.travelplatform.dto.request;

import com.travelplatform.service.gateway.model.CabinClass;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Query parameters of {@code GET /api/v1/flights/search} (FR-07, FR-08).
 *
 * The route, the dates, the passengers and the cabin go to the provider;
 * everything else is applied by the service, so the real provider and the mock
 * filter and sort identically. Prices are per passenger (the offer total divided by
 * everyone who travels), taxes included, as on the results screen.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FlightSearchRequest {

    @NotBlank(message = "Origin is required")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "Origin must be a three letter IATA code")
    private String origin;

    @NotBlank(message = "Destination is required")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "Destination must be a three letter IATA code")
    private String destination;

    @NotNull(message = "Departure date is required")
    @FutureOrPresent(message = "Departure date cannot be in the past")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate departureDate;

    /** Leave empty for a one-way search. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate returnDate;

    @Min(value = 1, message = "At least one adult is required")
    @Max(value = 9, message = "At most nine adults are supported")
    @Builder.Default
    private int adults = 1;

    /** Children aged 2 to 11, each with a seat. */
    @Min(value = 0, message = "Children cannot be negative")
    @Max(value = 8, message = "At most eight children are supported")
    @Builder.Default
    private int children = 0;

    /** Infants under 2 on an adult's lap, no seat. */
    @Min(value = 0, message = "Infants cannot be negative")
    @Max(value = 9, message = "At most nine infants are supported")
    @Builder.Default
    private int infants = 0;

    @Builder.Default
    private CabinClass cabinClass = CabinClass.ECONOMY;

    /** Highest number of stops on any leg; 0 means direct flights only. Empty keeps everything. */
    @Min(value = 0, message = "Stops cannot be negative")
    @Max(value = 5, message = "Stops cannot exceed five")
    private Integer maxStops;

    /** Carrier IATA codes to keep, for example TK and TP. */
    private List<String> airlines;

    @DecimalMin(value = "0.0", message = "Minimum price cannot be negative")
    private BigDecimal minPrice;

    @DecimalMin(value = "0.0", message = "Maximum price cannot be negative")
    private BigDecimal maxPrice;

    /** Parts of the day of the first departure to keep; several may be chosen. */
    private List<DepartureTimeBand> departureTimes;

    /** Keep only fares with a checked bag included. */
    private boolean checkedBagIncluded;

    @Builder.Default
    private FlightSortOption sort = FlightSortOption.PRICE_ASC;

    @Min(value = 0, message = "Page cannot be negative")
    @Builder.Default
    private int page = 0;

    @Min(value = 1, message = "Page size must be at least one")
    @Max(value = 50, message = "Page size cannot exceed fifty")
    @Builder.Default
    private int size = 20;

    @AssertTrue(message = "Origin and destination must be different")
    public boolean isRouteValid() {
        return origin == null || destination == null || !origin.equalsIgnoreCase(destination);
    }

    @AssertTrue(message = "Return date must not be before the departure date")
    public boolean isReturnDateValid() {
        return returnDate == null || departureDate == null || !returnDate.isBefore(departureDate);
    }

    @AssertTrue(message = "Adults and children together must not exceed nine")
    public boolean isSeatCountValid() {
        return adults + children <= 9;
    }

    @AssertTrue(message = "Each infant needs an adult: infants must not exceed adults")
    public boolean isInfantCountValid() {
        return infants <= adults;
    }

    @AssertTrue(message = "Maximum price cannot be below minimum price")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || maxPrice.compareTo(minPrice) >= 0;
    }
}
