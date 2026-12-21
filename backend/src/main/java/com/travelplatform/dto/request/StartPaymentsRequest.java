package com.travelplatform.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The bookings to pay together on one checkout page. */
public record StartPaymentsRequest(@NotEmpty @Size(max = 10) List<@NotNull Long> bookingIds) {
}
