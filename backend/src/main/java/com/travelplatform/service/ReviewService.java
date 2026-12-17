package com.travelplatform.service;

import com.travelplatform.dto.request.CreateReviewRequest;
import com.travelplatform.dto.request.UpdateReviewRequest;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.dto.response.ReviewEligibilityResponse;
import com.travelplatform.dto.response.ReviewPageResponse;
import com.travelplatform.dto.response.ReviewResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Review;
import com.travelplatform.entity.ReviewStatus;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.exception.ReviewRuleException;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reviews and ratings (WBS-12.1, FR-40, FR-55 to FR-57, glossary 4.4 and 4.5).
 *
 * The rules, in the order they are checked when a review is written:
 * the booking must be the caller's own (otherwise it "does not exist"), must be
 * COMPLETED, must be a hotel or package booking, must be linked to a hotel or
 * package record, and neither the booking nor the hotel/package may have a
 * review of this user already. A deleted review still counts, so deleting one
 * never lets its author write another for the same target.
 *
 * A hotel inside a booked package cannot be reviewed on its own: the review is
 * always about what the booking is for, so a package booking reviews the
 * package.
 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    static final String NO_COMPLETED_BOOKING = "NO_COMPLETED_BOOKING";
    static final String ALREADY_REVIEWED = "ALREADY_REVIEWED";

    private static final int MAX_PAGE_SIZE = 50;

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;

    // ------------------------------------------------------------------ write

    @Transactional
    public ReviewResponse create(CreateReviewRequest request) {
        Long userId = currentUserProvider.currentUserId();
        Booking booking = bookingRepository.findByIdAndUserId(request.getBookingId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with id: " + request.getBookingId()));

        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ReviewRuleException("Only a completed booking can be reviewed");
        }
        if (booking.getItemType() == BookingItemType.FLIGHT) {
            throw new BadRequestException("Only hotels and packages can be reviewed, not flights");
        }
        Long hotelId = booking.getItemType() == BookingItemType.HOTEL ? booking.getHotelId() : null;
        Long packageId = booking.getItemType() == BookingItemType.PACKAGE ? booking.getPackageId() : null;
        if (hotelId == null && packageId == null) {
            throw new ReviewRuleException("This booking is not linked to a hotel or package record yet");
        }

        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new ReviewRuleException("This booking has already been reviewed");
        }
        boolean alreadyReviewedTarget = hotelId != null
                ? reviewRepository.existsByUserIdAndHotelId(userId, hotelId)
                : reviewRepository.existsByUserIdAndPackageId(userId, packageId);
        if (alreadyReviewedTarget) {
            throw new ReviewRuleException(
                    "You have already reviewed this " + (hotelId != null ? "hotel" : "package"));
        }

        Review review = Review.builder()
                .userId(userId)
                .bookingId(booking.getId())
                .hotelId(hotelId)
                .packageId(packageId)
                .rating(request.getRating().shortValue())
                .comment(request.getComment().trim())
                .status(ReviewStatus.PUBLISHED)
                .build();
        try {
            review = reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException race) {
            // two requests at once: the unique constraints decided
            throw new ReviewRuleException("You have already reviewed this booking or this item");
        }
        return toResponse(review, nameOf(userRepository.findById(userId).orElse(null)));
    }

    /**
     * The author changes the rating and the text of their own published review. Someone else's review looks
     * like a missing one (404), so ids cannot be probed. A deleted review stays deleted.
     */
    @Transactional
    public ReviewResponse update(Long reviewId, UpdateReviewRequest request) {
        Long userId = currentUserProvider.currentUserId();
        Review review = reviewRepository.findById(reviewId)
                .filter(found -> found.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Review not found with id: " + reviewId));
        if (review.getStatus() != ReviewStatus.PUBLISHED) {
            throw new ReviewRuleException("A deleted review cannot be edited");
        }
        review.setRating(request.getRating().shortValue());
        review.setComment(request.getComment().trim());
        Review saved = reviewRepository.saveAndFlush(review);
        return toResponse(saved, nameOf(userRepository.findById(userId).orElse(null)));
    }

    /** Admin moderation (UC-16): PUBLISHED to DELETED. The row stays, so the author cannot review again. */
    @Transactional
    public ReviewResponse delete(Long reviewId) {
        Long adminId = currentUserProvider.currentUserId();
        Review review = reviewRepository.findById(reviewId)
                .filter(found -> found.getStatus() == ReviewStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Review not found or already deleted: " + reviewId));
        review.setStatus(ReviewStatus.DELETED);
        review.setDeletedBy(adminId);
        review.setDeletedAt(Instant.now(clock));
        Review saved = reviewRepository.saveAndFlush(review);
        return toResponse(saved, nameOf(userRepository.findById(saved.getUserId()).orElse(null)));
    }

    // ------------------------------------------------------------------- read

    /** Published reviews of a hotel or a package, newest first, with the average of all of them. */
    @Transactional(readOnly = true)
    public ReviewPageResponse list(Long hotelId, Long packageId, int page, int size) {
        if ((hotelId == null) == (packageId == null)) {
            throw new BadRequestException("Give exactly one of hotelId and packageId");
        }
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Review> reviews = hotelId != null
                ? reviewRepository.findByHotelIdAndStatus(hotelId, ReviewStatus.PUBLISHED, pageable)
                : reviewRepository.findByPackageIdAndStatus(packageId, ReviewStatus.PUBLISHED, pageable);

        Set<Long> authorIds = reviews.getContent().stream().map(Review::getUserId).collect(Collectors.toSet());
        Map<Long, User> authors = new HashMap<>();
        userRepository.findAllById(authorIds).forEach(user -> authors.put(user.getId(), user));

        List<ReviewResponse> content = reviews.getContent().stream()
                .map(review -> toResponse(review, nameOf(authors.get(review.getUserId()))))
                .toList();

        return ReviewPageResponse.builder()
                .content(content)
                .page(reviews.getNumber())
                .size(reviews.getSize())
                .totalElements(reviews.getTotalElements())
                .totalPages(reviews.getTotalPages())
                .rating(hotelId != null ? ratingForHotel(hotelId) : ratingForPackage(packageId))
                .build();
    }

    /** Whether the caller may write a review for this target now, and for which booking. */
    @Transactional(readOnly = true)
    public ReviewEligibilityResponse eligibility(Long hotelId, Long packageId) {
        if ((hotelId == null) == (packageId == null)) {
            throw new BadRequestException("Give exactly one of hotelId and packageId");
        }
        Long userId = currentUserProvider.currentUserId();

        boolean alreadyReviewed = hotelId != null
                ? reviewRepository.existsByUserIdAndHotelId(userId, hotelId)
                : reviewRepository.existsByUserIdAndPackageId(userId, packageId);
        if (alreadyReviewed) {
            Optional<Review> mine = hotelId != null
                    ? reviewRepository.findByUserIdAndHotelIdAndStatus(userId, hotelId, ReviewStatus.PUBLISHED)
                    : reviewRepository.findByUserIdAndPackageIdAndStatus(userId, packageId, ReviewStatus.PUBLISHED);
            String author = nameOf(userRepository.findById(userId).orElse(null));
            return ReviewEligibilityResponse.builder()
                    .eligible(false)
                    .reason(ALREADY_REVIEWED)
                    .myReview(mine.map(review -> toResponse(review, author)).orElse(null))
                    .build();
        }

        List<Booking> completed = hotelId != null
                ? bookingRepository.findByUserIdAndItemTypeAndHotelIdAndStatusOrderByIdAsc(
                        userId, BookingItemType.HOTEL, hotelId, BookingStatus.COMPLETED)
                : bookingRepository.findByUserIdAndItemTypeAndPackageIdAndStatusOrderByIdAsc(
                        userId, BookingItemType.PACKAGE, packageId, BookingStatus.COMPLETED);
        if (completed.isEmpty()) {
            return notEligible(NO_COMPLETED_BOOKING);
        }
        return ReviewEligibilityResponse.builder()
                .eligible(true)
                .bookingId(completed.get(0).getId())
                .build();
    }

    public RatingResponse ratingForHotel(Long hotelId) {
        return toRating(reviewRepository.aggregateForHotel(hotelId, ReviewStatus.PUBLISHED));
    }

    public RatingResponse ratingForPackage(Long packageId) {
        return toRating(reviewRepository.aggregateForPackage(packageId, ReviewStatus.PUBLISHED));
    }

    // ---------------------------------------------------------------- helpers

    private static ReviewEligibilityResponse notEligible(String reason) {
        return ReviewEligibilityResponse.builder().eligible(false).reason(reason).build();
    }

    static RatingResponse toRating(ReviewRepository.RatingAggregate aggregate) {
        long count = aggregate == null || aggregate.getReviewCount() == null ? 0 : aggregate.getReviewCount();
        Double average = count == 0 || aggregate == null ? null : aggregate.getAverage();
        return RatingResponse.builder().average(average).count(count).build();
    }

    /** "Elif K." - first name and the initial of the last name. */
    static String nameOf(User user) {
        if (user == null) {
            return "Traveler";
        }
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        String initial = last.isEmpty() ? "" : " " + last.substring(0, 1).toUpperCase() + ".";
        return user.getFirstName().trim() + initial;
    }

    private static ReviewResponse toResponse(Review review, String authorName) {
        return ReviewResponse.builder()
                .id(review.getId())
                .rating(review.getRating())
                .comment(review.getComment())
                .authorName(authorName)
                .hotelId(review.getHotelId())
                .packageId(review.getPackageId())
                .status(review.getStatus())
                .createdAt(review.getCreatedAt())
                .build();
    }
}
