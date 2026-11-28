package com.travelplatform.dto.request;

import com.travelplatform.service.gateway.model.BoardType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Query parameters of {@code GET /api/v1/hotels/search} (FR-12, FR-13).
 *
 * Setters are needed because Spring binds query parameters onto this object.
 * The city and the dates go to the provider; everything else is applied by the
 * service, so two providers cannot filter differently.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HotelSearchRequest {

    @NotBlank(message = "City is required")
    @Size(max = 100, message = "City cannot exceed 100 characters")
    private String city;

    @Size(min = 2, max = 2, message = "Country code must be two letters")
    @Builder.Default
    private String countryCode = "TR";

    @NotNull(message = "Check-in date is required")
    private LocalDate checkIn;

    @NotNull(message = "Check-out date is required")
    private LocalDate checkOut;

    @Min(value = 1, message = "At least one adult is required")
    @Max(value = 9, message = "At most nine adults are supported")
    @Builder.Default
    private int adults = 2;

    @Min(value = 1, message = "At least one room is required")
    @Max(value = 5, message = "At most five rooms are supported")
    @Builder.Default
    private int rooms = 1;

    @Size(min = 3, max = 3, message = "Currency must be a three letter code")
    private String currency;

    @DecimalMin(value = "0.0", message = "Minimum price cannot be negative")
    private BigDecimal minPrice;

    @DecimalMin(value = "0.0", message = "Maximum price cannot be negative")
    private BigDecimal maxPrice;

    /** Lowest acceptable average of our own reviews, 0 to 5. */
    @DecimalMin(value = "0.0", message = "Minimum rating cannot be negative")
    @Max(value = 5, message = "Minimum rating cannot be above five")
    private Double minRating;

    /** Star ratings to keep, for example 4 and 5. */
    private List<Short> stars;

    /** Amenity codes that must all be present, for example WIFI and POOL. */
    private List<String> amenities;

    private BoardType boardType;

    @Builder.Default
    private HotelSortOption sort = HotelSortOption.PRICE_ASC;

    @Min(value = 0, message = "Page cannot be negative")
    @Builder.Default
    private int page = 0;

    @Min(value = 1, message = "Page size must be at least one")
    @Max(value = 50, message = "Page size cannot exceed fifty")
    @Builder.Default
    private int size = 20;

    @AssertTrue(message = "Check-out must be after check-in")
    public boolean isStayValid() {
        return checkIn == null || checkOut == null || checkOut.isAfter(checkIn);
    }

    @AssertTrue(message = "Maximum price cannot be below minimum price")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || maxPrice.compareTo(minPrice) >= 0;
    }
}
