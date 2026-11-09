package com.travelplatform.dto.request;

import com.travelplatform.entity.BookingItemType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** Body of POST /api/v1/bookings. */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateBookingRequest {

    @NotNull
    private BookingItemType itemType;

    private Long hotelId;

    private Long packageId;

    private String externalOfferId;

    // Max 32767 because the database column is a smallint.
    @NotNull
    @Min(1)
    @Max(32767)
    private Integer travelerCount;

    @NotNull
    private LocalDate serviceStartDate;

    @NotNull
    private LocalDate serviceEndDate;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 10, fraction = 2)
    private BigDecimal totalAmount;

    @NotNull
    @Pattern(regexp = "^[A-Z]{3}$")
    private String currency;

    private Map<String, Object> snapshotDetails;
}
