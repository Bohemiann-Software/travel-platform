package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

/**
 * Average of our own published reviews and how many they are. It is kept
 * separate from the provider's own score, which is carried in a different
 * field, because the two must never be mixed or shown as one number
 * (travel API research v1.0, section 4).
 */
@Getter
@Builder
public class RatingResponse {

    /** Null when the hotel has no published review yet. */
    private Double average;

    private long count;
}
