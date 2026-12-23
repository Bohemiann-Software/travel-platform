package com.travelplatform.dto.request;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.entity.BookingItemType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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

    private static final int MAX_SNAPSHOT_CHARACTERS = 10_000;
    private static final ObjectMapper JSON = new ObjectMapper();

    @NotNull
    private BookingItemType itemType;

    private Long hotelId;

    private Long packageId;

    @Size(max = 36)
    private String startingOptionKey;

    // The column is TEXT; this cap only keeps a request from sending an unbounded value.
    @Size(max = 4000)
    private String externalOfferId;

    // Max 32767 because the database column is a smallint.
    @NotNull
    @Min(1)
    @Max(32767)
    private Integer travelerCount;

    @Min(1)
    @Max(2)
    private Integer adultCount;

    @Min(0)
    @Max(32766)
    private Integer childCount;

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

    // Free-form copy of what the traveler saw.
    @Size(max = 50)
    private Map<String, Object> snapshotDetails;

    /** The entry count alone does not bound the document (one value can be huge), so its size is capped too. */
    @AssertTrue(message = "snapshotDetails is too large (at most 10000 characters as JSON)")
    public boolean isSnapshotDetailsSmallEnough() {
        if (snapshotDetails == null) {
            return true;
        }
        try {
            return JSON.writeValueAsString(snapshotDetails).length() <= MAX_SNAPSHOT_CHARACTERS;
        } catch (JsonProcessingException e) {
            return false;
        }
    }
}
