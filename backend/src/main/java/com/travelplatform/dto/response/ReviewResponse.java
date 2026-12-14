package com.travelplatform.dto.response;

import com.travelplatform.entity.ReviewStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * One review as the pages show it. The author appears as first name and the
 * initial of the last name ("Elif K."); the e-mail address and the user id are
 * never returned (NFR-13).
 */
@Getter
@Builder
public class ReviewResponse {

    private Long id;
    private int rating;
    private String comment;
    private String authorName;
    private Long hotelId;
    private Long packageId;
    private ReviewStatus status;
    private LocalDateTime createdAt;
}
