package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A traveler's review and star rating (1 to 5) of the hotel or package of one
 * of their COMPLETED bookings (FR-55 to FR-57).
 *
 * Exactly one of {@code hotelId} and {@code packageId} is set. Both are plain
 * columns like in {@link Booking}: the packages table does not exist yet.
 * A deleted review keeps its row (status DELETED), which is what stops the
 * author from writing a second review for the same hotel or package.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "reviews")
public class Review extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "booking_id", nullable = false, unique = true)
    private Long bookingId;

    @Column(name = "hotel_id")
    private Long hotelId;

    @Column(name = "package_id")
    private Long packageId;

    @Column(name = "rating", nullable = false)
    private short rating;

    @Column(name = "comment", nullable = false, length = 2000)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private ReviewStatus status;

    @Column(name = "deleted_by")
    private Long deletedBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
