package com.travelplatform.dto.request;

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

/**
 * A review is written for one completed booking. The hotel or package that is
 * reviewed is the one of that booking, so the client cannot review something
 * it did not book.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReviewRequest {

    @NotNull(message = "The booking is required")
    private Long bookingId;

    @NotNull(message = "A rating is required")
    @Min(value = 1, message = "The rating must be between 1 and 5")
    @Max(value = 5, message = "The rating must be between 1 and 5")
    private Integer rating;

    @NotBlank(message = "A comment is required")
    @Size(max = 2000, message = "The comment can have at most 2000 characters")
    private String comment;
}
