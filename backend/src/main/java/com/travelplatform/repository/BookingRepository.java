package com.travelplatform.repository;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /** The bookings a traveller still sees: the ones removed from My bookings are left out. */
    List<Booking> findByUserIdAndDeletedByUserAtIsNullOrderByCreatedAtDesc(Long userId);

    Optional<Booking> findByIdAndUserId(Long id, Long userId);

    boolean existsByBookingNumber(String bookingNumber);

    List<Booking> findByUserIdAndPackageIdAndStatus(Long userId, Long packageId, BookingStatus status);

    boolean existsByUserIdAndPackageIdAndStatusIn(Long userId, Long packageId, Collection<BookingStatus> statuses);

    /** For the admin's search box: any part of the reference. */
    Page<Booking> findByBookingNumberContainingIgnoreCase(String part, Pageable pageable);

    /**
     * Bookings of the accounts whose email contains {@code email}, narrowed by part of the reference; an empty
     * reference part keeps them all. locate() rather than like, so that "_" in an address is just a character.
     */
    @Query("select b from Booking b where locate(lower(:reference), lower(b.bookingNumber)) > 0 "
            + "and b.userId in (select u.id from User u where locate(lower(:email), lower(u.email)) > 0)")
    Page<Booking> findByOwnerEmail(@Param("email") String email, @Param("reference") String reference,
                                   Pageable pageable);

    boolean existsByPackageIdAndStartingOptionKeyAndServiceStartDateAfter(
            Long packageId, String startingOptionKey, LocalDate date);

    boolean existsByPackageIdAndStartingOptionKeyIsNullAndServiceStartDateAfter(Long packageId, LocalDate date);

    boolean existsByPackageIdAndStartingOptionKeyIsNotNullAndServiceStartDateAfter(Long packageId, LocalDate date);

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

    @Query("""
            select coalesce(sum(b.travelerCount), 0)
            from Booking b
            where b.packageId = :packageId and b.startingOptionKey = :optionKey and b.status in :statuses
            """)
    Long countSeatsForStartingOption(@Param("packageId") Long packageId,
                                     @Param("optionKey") String optionKey,
                                     @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
            select b.packageId as packageId, b.startingOptionKey as optionKey, sum(b.travelerCount) as seats
            from Booking b
            where b.packageId in :packageIds and b.startingOptionKey is not null and b.status in :statuses
            group by b.packageId, b.startingOptionKey
            """)
    List<StartingOptionSeats> countSeatsByStartingOption(@Param("packageIds") Collection<Long> packageIds,
                                                         @Param("statuses") Collection<BookingStatus> statuses);

    interface StartingOptionSeats {
        Long getPackageId();
        String getOptionKey();
        Long getSeats();
    }

    @Query("select b.id from Booking b where b.status = :status and b.expiresAt <= :now")
    List<Long> findIdsByStatusAndExpiresAtLessThanEqual(@Param("status") BookingStatus status,
                                                        @Param("now") Instant now);

    @Query("select b.id from Booking b where b.status = :status and b.serviceEndDate < :today")
    List<Long> findIdsByStatusAndServiceEndDateBefore(@Param("status") BookingStatus status,
                                                      @Param("today") LocalDate today);
}
