package com.travelplatform.service;

import com.travelplatform.dto.request.CreateReviewRequest;
import com.travelplatform.dto.request.UpdateReviewRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The review rules of glossary 4.5 and FR-55 to FR-57, with the repositories mocked so each rule
 * can be hit on its own. The constraints that back them up are tested in ReviewMigrationTest.
 */
class ReviewServiceTest {

    private static final long USER_ID = 7L;
    private static final long ADMIN_ID = 1L;
    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private ReviewRepository reviews;
    private BookingRepository bookings;
    private UserRepository users;
    private CurrentUserProvider currentUser;
    private ReviewService service;

    @BeforeEach
    void setUp() {
        reviews = mock(ReviewRepository.class);
        bookings = mock(BookingRepository.class);
        users = mock(UserRepository.class);
        currentUser = mock(CurrentUserProvider.class);
        service = new ReviewService(reviews, bookings, users, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));

        when(currentUser.currentUserId()).thenReturn(USER_ID);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user(USER_ID, "Elif", "Kaya")));
        when(reviews.saveAndFlush(any(Review.class))).thenAnswer(call -> {
            Review review = call.getArgument(0);
            review.setId(100L);
            return review;
        });
    }

    private static User user(long id, String first, String last) {
        User user = User.builder().email(first + "@example.com").passwordHash("!")
                .firstName(first).lastName(last).build();
        user.setId(id);
        return user;
    }

    private static Booking booking(long id, BookingItemType type, BookingStatus status, Long hotelId, Long packageId) {
        Booking booking = Booking.builder().itemType(type).status(status).hotelId(hotelId).packageId(packageId).build();
        booking.setId(id);
        return booking;
    }

    private void givenBooking(Booking booking) {
        when(bookings.findByIdAndUserId(booking.getId(), USER_ID)).thenReturn(Optional.of(booking));
    }

    private static CreateReviewRequest request(long bookingId, int rating, String comment) {
        return CreateReviewRequest.builder().bookingId(bookingId).rating(rating).comment(comment).build();
    }

    @Test
    @DisplayName("a completed hotel booking can be reviewed; the review is about that booking's hotel")
    void create_hotelBooking_storesPublishedReview() {
        givenBooking(booking(5, BookingItemType.HOTEL, BookingStatus.COMPLETED, 42L, null));

        ReviewResponse response = service.create(request(5, 4, "  Lovely stay  "));

        ArgumentCaptor<Review> saved = ArgumentCaptor.forClass(Review.class);
        verify(reviews).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getBookingId()).isEqualTo(5L);
        assertThat(saved.getValue().getHotelId()).isEqualTo(42L);
        assertThat(saved.getValue().getPackageId()).isNull();
        assertThat(saved.getValue().getRating()).isEqualTo((short) 4);
        assertThat(saved.getValue().getComment()).isEqualTo("Lovely stay");
        assertThat(saved.getValue().getStatus()).isEqualTo(ReviewStatus.PUBLISHED);
        assertThat(response.getAuthorName()).isEqualTo("Elif K.");
    }

    @Test
    @DisplayName("a package booking reviews the package, never a hotel inside it")
    void create_packageBooking_reviewsThePackage() {
        givenBooking(booking(6, BookingItemType.PACKAGE, BookingStatus.COMPLETED, null, 9L));

        service.create(request(6, 5, "Great package"));

        ArgumentCaptor<Review> saved = ArgumentCaptor.forClass(Review.class);
        verify(reviews).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getPackageId()).isEqualTo(9L);
        assertThat(saved.getValue().getHotelId()).isNull();
    }

    @Test
    @DisplayName("another user's booking does not exist for the caller (404, nothing is revealed)")
    void create_foreignBooking_isNotFound() {
        when(bookings.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(5, 4, "Nice")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a booking that is not COMPLETED cannot be reviewed")
    void create_notCompleted_isRefused() {
        for (BookingStatus status : List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED,
                BookingStatus.CANCELLED, BookingStatus.EXPIRED)) {
            givenBooking(booking(5, BookingItemType.HOTEL, status, 42L, null));

            assertThatThrownBy(() -> service.create(request(5, 4, "Nice")))
                    .as(status.name())
                    .isInstanceOf(ReviewRuleException.class)
                    .hasMessageContaining("completed");
        }
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a flight booking cannot be reviewed")
    void create_flight_isRefused() {
        givenBooking(booking(5, BookingItemType.FLIGHT, BookingStatus.COMPLETED, null, null));

        assertThatThrownBy(() -> service.create(request(5, 4, "Nice")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("a hotel booking without a stored hotel record is refused with a clear reason")
    void create_bookingWithoutHotelRecord_isRefused() {
        givenBooking(booking(5, BookingItemType.HOTEL, BookingStatus.COMPLETED, null, null));

        assertThatThrownBy(() -> service.create(request(5, 4, "Nice")))
                .isInstanceOf(ReviewRuleException.class)
                .hasMessageContaining("not linked");
    }

    @Test
    @DisplayName("one review per booking")
    void create_secondReviewForTheSameBooking_isRefused() {
        givenBooking(booking(5, BookingItemType.HOTEL, BookingStatus.COMPLETED, 42L, null));
        when(reviews.existsByBookingId(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(5, 4, "Again")))
                .isInstanceOf(ReviewRuleException.class)
                .hasMessageContaining("booking");
    }

    @Test
    @DisplayName("one review per user and hotel, even when the first one was deleted")
    void create_secondReviewForTheSameHotel_isRefused() {
        givenBooking(booking(8, BookingItemType.HOTEL, BookingStatus.COMPLETED, 42L, null));
        when(reviews.existsByUserIdAndHotelId(USER_ID, 42L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(8, 4, "Second stay")))
                .isInstanceOf(ReviewRuleException.class)
                .hasMessageContaining("hotel");
    }

    @Test
    @DisplayName("one review per user and package")
    void create_secondReviewForTheSamePackage_isRefused() {
        givenBooking(booking(8, BookingItemType.PACKAGE, BookingStatus.COMPLETED, null, 9L));
        when(reviews.existsByUserIdAndPackageId(USER_ID, 9L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(8, 4, "Again")))
                .isInstanceOf(ReviewRuleException.class)
                .hasMessageContaining("package");
    }

    @Test
    @DisplayName("an admin deletes a review: status, who and when are recorded")
    void delete_marksTheReviewDeleted() {
        Review review = Review.builder().userId(USER_ID).bookingId(5L).hotelId(42L).rating((short) 2)
                .comment("Bad").status(ReviewStatus.PUBLISHED).build();
        review.setId(100L);
        when(currentUser.currentUserId()).thenReturn(ADMIN_ID);
        when(reviews.findById(100L)).thenReturn(Optional.of(review));

        ReviewResponse response = service.delete(100L);

        assertThat(review.getStatus()).isEqualTo(ReviewStatus.DELETED);
        assertThat(review.getDeletedBy()).isEqualTo(ADMIN_ID);
        assertThat(review.getDeletedAt()).isEqualTo(NOW);
        assertThat(response.getStatus()).isEqualTo(ReviewStatus.DELETED);
    }

    @Test
    @DisplayName("a deleted review is gone: deleting it again is a 404 and it is never restored")
    void delete_alreadyDeleted_isNotFound() {
        Review review = Review.builder().userId(USER_ID).bookingId(5L).hotelId(42L).rating((short) 2)
                .comment("Bad").status(ReviewStatus.DELETED).build();
        review.setId(100L);
        when(reviews.findById(100L)).thenReturn(Optional.of(review));

        assertThatThrownBy(() -> service.delete(100L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("listing needs exactly one of hotelId and packageId")
    void list_needsExactlyOneTarget() {
        assertThatThrownBy(() -> service.list(null, null, 0, 10)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.list(1L, 2L, 0, 10)).isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("the average and count come from the published reviews and are null/0 without any")
    void ratingForHotel_usesPublishedReviewsOnly() {
        ReviewRepository.RatingAggregate none = aggregate(null, 0L);
        ReviewRepository.RatingAggregate some = aggregate(4.5, 2L);
        when(reviews.aggregateForHotel(1L, ReviewStatus.PUBLISHED)).thenReturn(none);
        when(reviews.aggregateForHotel(2L, ReviewStatus.PUBLISHED)).thenReturn(some);

        assertThat(service.ratingForHotel(1L).getAverage()).isNull();
        assertThat(service.ratingForHotel(1L).getCount()).isZero();
        assertThat(service.ratingForHotel(2L).getAverage()).isEqualTo(4.5);
        assertThat(service.ratingForHotel(2L).getCount()).isEqualTo(2L);
    }

    @Test
    @DisplayName("eligible when there is a completed booking and no review yet")
    void eligibility_completedBookingWithoutReview_isEligible() {
        when(bookings.findByUserIdAndItemTypeAndHotelIdAndStatusOrderByIdAsc(
                USER_ID, BookingItemType.HOTEL, 42L, BookingStatus.COMPLETED))
                .thenReturn(List.of(booking(5, BookingItemType.HOTEL, BookingStatus.COMPLETED, 42L, null)));

        ReviewEligibilityResponse response = service.eligibility(42L, null);

        assertThat(response.isEligible()).isTrue();
        assertThat(response.getBookingId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("not eligible without a completed booking, and not after a review (deleted or not)")
    void eligibility_reasons() {
        when(bookings.findByUserIdAndItemTypeAndHotelIdAndStatusOrderByIdAsc(
                anyLong(), any(), anyLong(), any())).thenReturn(List.of());

        ReviewEligibilityResponse noBooking = service.eligibility(42L, null);
        assertThat(noBooking.isEligible()).isFalse();
        assertThat(noBooking.getReason()).isEqualTo("NO_COMPLETED_BOOKING");

        when(reviews.existsByUserIdAndHotelId(USER_ID, 42L)).thenReturn(true);
        ReviewEligibilityResponse reviewed = service.eligibility(42L, null);
        assertThat(reviewed.isEligible()).isFalse();
        assertThat(reviewed.getReason()).isEqualTo("ALREADY_REVIEWED");
    }

    private static Review review(long id, long authorId, ReviewStatus status) {
        Review review = Review.builder().userId(authorId).bookingId(5L).hotelId(42L).rating((short) 3)
                .comment("Fine").status(status).build();
        review.setId(id);
        return review;
    }

    @Test
    @DisplayName("the author changes the rating and the text of their published review")
    void update_ownPublishedReview_changesRatingAndComment() {
        when(reviews.findById(100L)).thenReturn(Optional.of(review(100, USER_ID, ReviewStatus.PUBLISHED)));

        ReviewResponse response = service.update(100L,
                UpdateReviewRequest.builder().rating(5).comment("  Even better the second time  ").build());

        ArgumentCaptor<Review> saved = ArgumentCaptor.forClass(Review.class);
        verify(reviews).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRating()).isEqualTo((short) 5);
        assertThat(saved.getValue().getComment()).isEqualTo("Even better the second time");
        // booking, target and author do not change
        assertThat(saved.getValue().getBookingId()).isEqualTo(5L);
        assertThat(saved.getValue().getHotelId()).isEqualTo(42L);
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(response.getRating()).isEqualTo(5);
        assertThat(response.getAuthorName()).isEqualTo("Elif K.");
    }

    @Test
    @DisplayName("someone else's review looks like a missing one and is not changed")
    void update_someoneElsesReview_isNotFound() {
        when(reviews.findById(100L)).thenReturn(Optional.of(review(100, 99L, ReviewStatus.PUBLISHED)));

        assertThatThrownBy(() -> service.update(100L,
                UpdateReviewRequest.builder().rating(1).comment("Hijacked").build()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(reviews, never()).saveAndFlush(any(Review.class));
    }

    @Test
    @DisplayName("a deleted review cannot be edited back to life")
    void update_deletedReview_isRefused() {
        when(reviews.findById(100L)).thenReturn(Optional.of(review(100, USER_ID, ReviewStatus.DELETED)));

        assertThatThrownBy(() -> service.update(100L,
                UpdateReviewRequest.builder().rating(5).comment("Again").build()))
                .isInstanceOf(ReviewRuleException.class);
        verify(reviews, never()).saveAndFlush(any(Review.class));
    }

    @Test
    @DisplayName("eligibility returns the caller's own published review when it was already written")
    void eligibility_alreadyReviewed_returnsMyReview() {
        when(reviews.existsByUserIdAndHotelId(USER_ID, 42L)).thenReturn(true);
        when(reviews.findByUserIdAndHotelIdAndStatus(USER_ID, 42L, ReviewStatus.PUBLISHED))
                .thenReturn(Optional.of(review(100, USER_ID, ReviewStatus.PUBLISHED)));

        ReviewEligibilityResponse response = service.eligibility(42L, null);

        assertThat(response.isEligible()).isFalse();
        assertThat(response.getReason()).isEqualTo("ALREADY_REVIEWED");
        assertThat(response.getMyReview().getId()).isEqualTo(100L);
        assertThat(response.getMyReview().getComment()).isEqualTo("Fine");
    }

    @Test
    @DisplayName("eligibility has no review to edit when the caller's review was deleted")
    void eligibility_deletedReview_hasNoMyReview() {
        when(reviews.existsByUserIdAndHotelId(USER_ID, 42L)).thenReturn(true);

        ReviewEligibilityResponse response = service.eligibility(42L, null);

        assertThat(response.getReason()).isEqualTo("ALREADY_REVIEWED");
        assertThat(response.getMyReview()).isNull();
    }

    @Test
    @DisplayName("the author is shown as first name and last initial, with a fallback")
    void nameOf_showsFirstNameAndInitial() {
        assertThat(ReviewService.nameOf(user(1, "Elif", "Kaya"))).isEqualTo("Elif K.");
        assertThat(ReviewService.nameOf(user(1, "Elif", " "))).isEqualTo("Elif");
        assertThat(ReviewService.nameOf(null)).isEqualTo("Traveler");
    }

    private static ReviewRepository.RatingAggregate aggregate(Double average, Long count) {
        return new ReviewRepository.RatingAggregate() {
            @Override
            public Double getAverage() {
                return average;
            }

            @Override
            public Long getReviewCount() {
                return count;
            }
        };
    }
}
