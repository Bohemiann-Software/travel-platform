package com.travelplatform.repository;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsByUserIdAndStatusIn(Long userId, Collection<BookingStatus> statuses);

    /** Keeps the bookings of a deleted account for the records, without the link to the person. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Booking b set b.userId = null where b.userId = :userId")
    int detachFromUser(@Param("userId") Long userId);

    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Booking> findByIdAndUserId(Long id, Long userId);

    boolean existsByBookingNumber(String bookingNumber);

    /** Completed bookings of a user for one hotel, oldest first (used to decide who may review it). */
    List<Booking> findByUserIdAndItemTypeAndHotelIdAndStatusOrderByIdAsc(
            Long userId, BookingItemType itemType, Long hotelId, BookingStatus status);

    /** Completed bookings of a user for one package, oldest first. */
    List<Booking> findByUserIdAndItemTypeAndPackageIdAndStatusOrderByIdAsc(
            Long userId, BookingItemType itemType, Long packageId, BookingStatus status);

    /** Travellers per departure date of one package, over the bookings in the given statuses. */
    @Query("""
            select b.serviceStartDate as departureDate, sum(b.travelerCount) as seats
            from Booking b
            where b.packageId = :packageId and b.status in :statuses
            group by b.serviceStartDate
            """)
    List<DepartureSeats> countSeatsByDeparture(@Param("packageId") Long packageId,
                                               @Param("statuses") Collection<BookingStatus> statuses);

    interface DepartureSeats {
        LocalDate getDepartureDate();

        Long getSeats();
    }

    @Query("select b.id from Booking b where b.status = :status and b.expiresAt <= :now")
    List<Long> findIdsByStatusAndExpiresAtLessThanEqual(@Param("status") BookingStatus status,
                                                        @Param("now") Instant now);

    @Query("select b.id from Booking b where b.status = :status and b.serviceEndDate < :today")
    List<Long> findIdsByStatusAndServiceEndDateBefore(@Param("status") BookingStatus status,
                                                      @Param("today") LocalDate today);
}
