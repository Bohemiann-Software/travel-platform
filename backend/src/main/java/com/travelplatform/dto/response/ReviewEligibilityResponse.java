package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

/**
 * Whether the caller may write a review for a hotel or package right now, so the
 * page can show or hide the "Write a review" button.
 * {@code reason} is NO_COMPLETED_BOOKING or ALREADY_REVIEWED when not eligible.
 */
@Getter
@Builder
public class ReviewEligibilityResponse {

    private boolean eligible;

    /** The completed booking the review would be written for; null when not eligible. */
    private Long bookingId;

    private String reason;

    /**
     * The caller's own published review of this hotel or package, when the reason is ALREADY_REVIEWED, so the
     * page can offer to edit it. Null otherwise, and null when the review was deleted.
     */
    private ReviewResponse myReview;
}
