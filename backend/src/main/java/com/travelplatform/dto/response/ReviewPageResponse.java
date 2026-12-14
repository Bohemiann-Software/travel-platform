package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** A page of published reviews together with the average of all of them. */
@Getter
@Builder
public class ReviewPageResponse {

    private List<ReviewResponse> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;

    /** Average and count over every published review of the target, not only this page. */
    private RatingResponse rating;
}
