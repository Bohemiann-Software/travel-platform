package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.User;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Uses the real transitioner and a real (in-memory) database, because the unit tests only fake the
 * optimistic lock failure. This proves a stale writer really loses against a payment that won.
 */
@SpringBootTest
@ActiveProfiles("test")
class BookingTransitionerDbTest {

    @Autowired
    private BookingTransitioner bookingTransitioner;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("a paid booking cannot be overwritten with EXPIRED by a writer that read it before the payment")
    void staleWriter_cannotOverwriteConfirmedBooking() {
        User user = userRepository.save(User.builder()
                .email(UUID.randomUUID() + "@test.local").passwordHash("!").firstName("T").lastName("U").build());
        Booking saved = bookingRepository.save(Booking.builder()
                .bookingNumber("PRN-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase())
                .userId(user.getId())
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .status(BookingStatus.PENDING_PAYMENT)
                .travelerCount((short) 1)
                .serviceStartDate(LocalDate.now().plusDays(5))
                .serviceEndDate(LocalDate.now().plusDays(6))
                .totalAmount(new BigDecimal("100.00"))
                .currency("TRY")
                .expiresAt(Instant.now().minusSeconds(60))
                .build());

        // The scheduler reads the booking first (still PENDING_PAYMENT) ...
        Booking readByScheduler = bookingRepository.findById(saved.getId()).orElseThrow();
        // ... then the payment confirms it ...
        bookingTransitioner.apply(saved.getId(), BookingStatus.CONFIRMED);
        // ... and only then the scheduler tries to write EXPIRED from its stale copy.
        readByScheduler.setStatus(BookingStatus.EXPIRED);

        assertThatThrownBy(() -> bookingRepository.saveAndFlush(readByScheduler))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(bookingRepository.findById(saved.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
    }
}
