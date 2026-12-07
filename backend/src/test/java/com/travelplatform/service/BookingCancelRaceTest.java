package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.User;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

/**
 * Real service, transitioner and in-memory database. The payment is slipped in exactly between the
 * status check of cancel and the write, which is the moment where it can be lost.
 */
@SpringBootTest
@ActiveProfiles("test")
class BookingCancelRaceTest {

    @Autowired
    private BookingService bookingService;
    @SpyBean
    private BookingTransitioner bookingTransitioner;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("a payment that arrives while the traveler is cancelling wins: cancel fails, booking stays CONFIRMED")
    void cancel_whilePaymentArrives_doesNotCancelThePaidBooking() {
        String email = UUID.randomUUID() + "@test.local";
        User user = userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName("T").lastName("U").build());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(email, null, List.of()));
        Long id = bookingRepository.save(Booking.builder()
                .bookingNumber("PRN-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .userId(user.getId())
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .status(BookingStatus.PENDING_PAYMENT)
                .travelerCount((short) 1)
                .serviceStartDate(LocalDate.now().plusDays(5))
                .serviceEndDate(LocalDate.now().plusDays(6))
                .totalAmount(new BigDecimal("100.00"))
                .currency("TRY")
                .expiresAt(Instant.now().plusSeconds(1800))
                .build()).getId();

        doAnswer(invocation -> {
            // Another thread, so it gets its own transaction, like a webhook request would.
            CompletableFuture.runAsync(() -> bookingTransitioner.apply(id, BookingStatus.CONFIRMED))
                    .get(10, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(bookingTransitioner).apply(anyLong(), eq(BookingStatus.CANCELLED));

        assertThatThrownBy(() -> bookingService.cancel(id)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(bookingRepository.findById(id).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }
}
