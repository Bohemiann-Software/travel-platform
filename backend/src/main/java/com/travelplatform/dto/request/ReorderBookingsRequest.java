package com.travelplatform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** The traveller's own order of My bookings: the ids from top to bottom. */
@Getter
@Setter
@NoArgsConstructor
public class ReorderBookingsRequest {

    @NotNull
    private List<@NotNull @Positive Long> bookingIds;
}
