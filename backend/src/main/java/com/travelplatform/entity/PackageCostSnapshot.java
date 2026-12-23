package com.travelplatform.entity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PackageCostSnapshot(
        @NotNull @Size(max = 200) List<@NotNull @Valid FlightCost> flights,
        @NotNull @Size(max = 100) List<@NotNull @Valid HotelCost> hotels) {

    public record FlightCost(
            @NotBlank @Size(max = 30) String source,
            @NotBlank @Size(max = 255) String offerId,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency) {}

    public record HotelCost(
            @NotNull @Positive Long hotelId,
            @Valid HotelQuote single,
            @Valid HotelQuote doubleOccupancy) {}

    public record HotelQuote(
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
            @NotNull LocalDate checkIn,
            @NotNull LocalDate checkOut,
            @NotNull @Min(1) @Max(5) Integer rooms) {}
}
