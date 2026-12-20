package com.travelplatform.repository;

import com.travelplatform.entity.Review;
import com.travelplatform.entity.ReviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    /** Average and number of reviews of one target. The average is null when there are none. */
    interface RatingAggregate {
        Double getAverage();

        Long getReviewCount();
    }

    /** The same per target, for a list of hotels or packages. */
    interface TargetRatingAggregate extends RatingAggregate {
        Long getTargetId();
    }

    boolean existsByBookingId(Long bookingId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Review r where r.userId = :userId")
    int deleteByAuthor(@Param("userId") Long userId);

    /** Moderation traces left by an administrator point at the account; they are cleared before it goes. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Review r set r.deletedBy = null where r.deletedBy = :userId")
    int clearModerator(@Param("userId") Long userId);

    boolean existsByUserIdAndHotelId(Long userId, Long hotelId);

    boolean existsByUserIdAndPackageId(Long userId, Long packageId);

    Optional<Review> findByUserIdAndHotelIdAndStatus(Long userId, Long hotelId, ReviewStatus status);

    Optional<Review> findByUserIdAndPackageIdAndStatus(Long userId, Long packageId, ReviewStatus status);

    Page<Review> findByHotelIdAndStatus(Long hotelId, ReviewStatus status, Pageable pageable);

    Page<Review> findByPackageIdAndStatus(Long packageId, ReviewStatus status, Pageable pageable);

    List<Review> findByBookingIdIn(Collection<Long> bookingIds);

    @Query("select avg(r.rating) as average, count(r) as reviewCount from Review r "
            + "where r.hotelId = :hotelId and r.status = :status")
    RatingAggregate aggregateForHotel(@Param("hotelId") Long hotelId, @Param("status") ReviewStatus status);

    @Query("select avg(r.rating) as average, count(r) as reviewCount from Review r "
            + "where r.packageId = :packageId and r.status = :status")
    RatingAggregate aggregateForPackage(@Param("packageId") Long packageId, @Param("status") ReviewStatus status);

    @Query("select r.hotelId as targetId, avg(r.rating) as average, count(r) as reviewCount from Review r "
            + "where r.hotelId in :hotelIds and r.status = :status group by r.hotelId")
    List<TargetRatingAggregate> aggregatesForHotels(@Param("hotelIds") Collection<Long> hotelIds,
                                                    @Param("status") ReviewStatus status);

    @Query("select r.packageId as targetId, avg(r.rating) as average, count(r) as reviewCount from Review r "
            + "where r.packageId in :packageIds and r.status = :status group by r.packageId")
    List<TargetRatingAggregate> aggregatesForPackages(@Param("packageIds") Collection<Long> packageIds,
                                                      @Param("status") ReviewStatus status);
}
