package com.travelplatform.controller;

import com.travelplatform.dto.request.CreateReviewRequest;
import com.travelplatform.dto.request.UpdateReviewRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.ReviewEligibilityResponse;
import com.travelplatform.dto.response.ReviewPageResponse;
import com.travelplatform.dto.response.ReviewResponse;
import com.travelplatform.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reviews and ratings of hotels and packages (FR-40, FR-55 to FR-57).
 * Reading the published reviews is public; writing needs a login and a
 * completed booking; deleting is for administrators.
 */
@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
@Tag(name = "Reviews", description = "Review and rate completed hotel and package bookings")
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping
    @Operation(summary = "List published reviews",
            description = "Reviews of one hotel (hotelId) or one package (packageId), newest first, "
                    + "with the average rating of all of them. Public.")
    public ResponseEntity<ApiResponse<ReviewPageResponse>> list(
            @RequestParam(required = false) Long hotelId,
            @RequestParam(required = false) Long packageId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.list(hotelId, packageId, page, size)));
    }

    @GetMapping("/eligibility")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Can I review this?",
            description = "Whether the caller has a completed, not yet reviewed booking for the hotel or package")
    public ResponseEntity<ApiResponse<ReviewEligibilityResponse>> eligibility(
            @RequestParam(required = false) Long hotelId,
            @RequestParam(required = false) Long packageId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.eligibility(hotelId, packageId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Write a review",
            description = "Reviews the hotel or package of one of the caller's completed bookings")
    public ResponseEntity<ApiResponse<ReviewResponse>> create(@Valid @RequestBody CreateReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(reviewService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Edit my review",
            description = "Changes the rating and the text of the caller's own published review")
    public ResponseEntity<ApiResponse<ReviewResponse>> update(@PathVariable Long id,
                                                              @Valid @RequestBody UpdateReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a review (admin)",
            description = "Sets the review to DELETED: it disappears from the pages and the average")
    public ResponseEntity<ApiResponse<ReviewResponse>> delete(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.delete(id)));
    }
}
