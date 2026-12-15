package com.travelplatform.repository;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Booking> findByIdAndUserId(Long id, Long userId);

    boolean existsByBookingNumber(String bookingNumber);

    /** Completed bookings of a user for one hotel, oldest first (used to decide who may review it). */
    List<Booking> findByUserIdAndItemTypeAndHotelIdAndStatusOrderByIdAsc(
            Long userId, BookingItemType itemType, Long hotelId, BookingStatus status);

    /** Completed bookings of a user for one package, oldest first. */
    List<Booking> findByUserIdAndItemTypeAndPackageIdAndStatusOrderByIdAsc(
            Long userId, BookingItemType itemType, Long packageId, BookingStatus status);

    @Query("select b.id from Booking b where b.status = :status and b.expiresAt <= :now")
    List<Long> findIdsByStatusAndExpiresAtLessThanEqual(@Param("status") BookingStatus status,
                                                        @Param("now") Instant now);

    @Query("select b.id from Booking b where b.status = :status and b.serviceEndDate < :today")
    List<Long> findIdsByStatusAndServiceEndDateBefore(@Param("status") BookingStatus status,
                                                      @Param("today") LocalDate today);
}
