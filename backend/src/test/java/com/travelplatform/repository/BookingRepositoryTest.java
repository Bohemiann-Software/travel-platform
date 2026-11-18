package com.travelplatform.repository;

import com.travelplatform.config.JpaConfig;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@Import(JpaConfig.class)
class BookingRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-11-07T10:00:00Z");

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private Booking booking(Long userId, String number, BookingStatus status, Instant expiresAt, LocalDate endDate) {
        return Booking.builder()
                .bookingNumber(number)
                .userId(userId)
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .status(status)
                .travelerCount((short) 2)
                .serviceStartDate(LocalDate.of(2026, 12, 1))
                .serviceEndDate(endDate)
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY")
                .expiresAt(expiresAt)
                .build();
    }

    private Booking pending(Long userId, String number) {
        return booking(userId, number, BookingStatus.PENDING_PAYMENT, NOW.plusSeconds(1800), LocalDate.of(2026, 12, 5));
    }

    @Test
    @DisplayName("findByUserIdOrderByCreatedAtDesc returns only that user's bookings, newest first")
    void findByUserId_returnsOnlyThatUsersNewestFirst() {
        Booking first = bookingRepository.saveAndFlush(pending(1L, "PRN-AAAA"));
        Booking second = bookingRepository.saveAndFlush(pending(1L, "PRN-BBBB"));
        bookingRepository.saveAndFlush(pending(2L, "PRN-CCCC"));
        // Set the creation times explicitly instead of sleeping, so the order never depends on the clock.
        jdbcTemplate.update("update bookings set created_at = ? where id = ?",
                java.sql.Timestamp.valueOf("2026-11-07 10:00:00"), first.getId());
        jdbcTemplate.update("update bookings set created_at = ? where id = ?",
                java.sql.Timestamp.valueOf("2026-11-07 10:05:00"), second.getId());

        List<Booking> result = bookingRepository.findByUserIdOrderByCreatedAtDesc(1L);

        assertThat(result).extracting(Booking::getId).containsExactly(second.getId(), first.getId());
    }

    @Test
    @DisplayName("findByIdAndUserId is empty for another user's booking")
    void findByIdAndUserId_otherUser_isEmpty() {
        Booking saved = bookingRepository.saveAndFlush(pending(1L, "PRN-AAAA"));

        assertThat(bookingRepository.findByIdAndUserId(saved.getId(), 1L)).isPresent();
        assertThat(bookingRepository.findByIdAndUserId(saved.getId(), 2L)).isEmpty();
    }

    @Test
    @DisplayName("existsByBookingNumber reports stored numbers")
    void existsByBookingNumber() {
        bookingRepository.saveAndFlush(pending(1L, "PRN-AAAA"));

        assertThat(bookingRepository.existsByBookingNumber("PRN-AAAA")).isTrue();
        assertThat(bookingRepository.existsByBookingNumber("PRN-ZZZZ")).isFalse();
    }

    @Test
    @DisplayName("overdue query returns only matching status with expiresAt <= now (boundary included)")
    void findIdsByStatusAndExpiresAtLessThanEqual_returnsOnlyOverdueMatchingStatus() {
        Booking overdue = bookingRepository.save(booking(1L, "PRN-AAAA", BookingStatus.PENDING_PAYMENT,
                NOW.minusSeconds(60), LocalDate.of(2026, 12, 5)));
        Booking exactlyNow = bookingRepository.save(booking(1L, "PRN-BBBB", BookingStatus.PENDING_PAYMENT,
                NOW, LocalDate.of(2026, 12, 5)));
        bookingRepository.save(booking(1L, "PRN-CCCC", BookingStatus.PENDING_PAYMENT,
                NOW.plusSeconds(60), LocalDate.of(2026, 12, 5)));
        bookingRepository.save(booking(1L, "PRN-DDDD", BookingStatus.CONFIRMED,
                NOW.minusSeconds(60), LocalDate.of(2026, 12, 5)));
        bookingRepository.flush();

        List<Long> ids = bookingRepository.findIdsByStatusAndExpiresAtLessThanEqual(BookingStatus.PENDING_PAYMENT, NOW);

        assertThat(ids).containsExactlyInAnyOrder(overdue.getId(), exactlyNow.getId());
    }

    @Test
    @DisplayName("finished query excludes bookings whose end date is today")
    void findIdsByStatusAndServiceEndDateBefore_excludesToday() {
        LocalDate today = LocalDate.of(2026, 11, 7);
        Booking yesterday = bookingRepository.save(booking(1L, "PRN-AAAA", BookingStatus.CONFIRMED,
                NOW.plusSeconds(60), today.minusDays(1)));
        bookingRepository.save(booking(1L, "PRN-BBBB", BookingStatus.CONFIRMED, NOW.plusSeconds(60), today));
        bookingRepository.save(booking(1L, "PRN-CCCC", BookingStatus.PENDING_PAYMENT,
                NOW.plusSeconds(60), today.minusDays(1)));
        bookingRepository.flush();

        List<Long> ids = bookingRepository.findIdsByStatusAndServiceEndDateBefore(BookingStatus.CONFIRMED, today);

        assertThat(ids).containsExactly(yesterday.getId());
    }

    @Test
    @DisplayName("a duplicate booking_number violates the unique constraint")
    void duplicateBookingNumber_violatesUniqueConstraint() {
        bookingRepository.saveAndFlush(pending(1L, "PRN-AAAA"));

        assertThatThrownBy(() -> bookingRepository.saveAndFlush(pending(2L, "PRN-AAAA")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("snapshotDetails round-trips a nested map")
    void snapshotDetails_roundTrips() {
        Booking booking = pending(1L, "PRN-AAAA");
        booking.setSnapshotDetails(Map.of("airline", "THY", "route", Map.of("from", "IST", "to", "ESB")));
        Booking saved = bookingRepository.saveAndFlush(booking);

        Booking reloaded = bookingRepository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded.getSnapshotDetails()).containsEntry("airline", "THY");
        assertThat(reloaded.getSnapshotDetails().get("route")).isEqualTo(Map.of("from", "IST", "to", "ESB"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("saving a stale copy throws an optimistic locking failure")
    void staleUpdate_throwsOptimisticLockingFailure() {
        Booking saved = bookingRepository.save(pending(1L, "PRN-LOCK"));
        try {
            Booking copyA = bookingRepository.findById(saved.getId()).orElseThrow();
            Booking copyB = bookingRepository.findById(saved.getId()).orElseThrow();

            copyA.setStatus(BookingStatus.CONFIRMED);
            bookingRepository.save(copyA);

            copyB.setStatus(BookingStatus.EXPIRED);
            assertThatThrownBy(() -> bookingRepository.save(copyB))
                    .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        } finally {
            bookingRepository.deleteAll();
        }
    }
}
