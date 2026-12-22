package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.model.CheckoutResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Real service and in-memory database. The traveler's browser and a retry hit the callback with the same
 * token at the same moment: the gateway must be asked once and the booking confirmed once.
 */
@SpringBootTest
@ActiveProfiles("test")
class PaymentCallbackRaceTest {

    @Autowired
    private PaymentService paymentService;
    @MockBean
    private PaymentGateway paymentGateway;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("two callbacks with the same token at once: the gateway answers one question, the booking is CONFIRMED")
    void callback_twoAtOnce_asksTheGatewayOnce() throws Exception {
        User user = userRepository.save(User.builder()
                .email(UUID.randomUUID() + "@test.local").passwordHash("!").firstName("T").lastName("U").build());
        String bookingNumber = "PRN-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Long bookingId = bookingRepository.save(Booking.builder()
                .bookingNumber(bookingNumber)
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
        String token = "race-" + UUID.randomUUID();
        Long paymentId = paymentRepository.save(Payment.builder()
                .bookingId(bookingId).gateway("MOCK").token(token)
                .amount(new BigDecimal("100.00")).currency("TRY").status(PaymentStatus.PENDING)
                .build()).getId();

        AtomicInteger gatewayCalls = new AtomicInteger();
        when(paymentGateway.retrieve(anyString(), anyString())).thenAnswer(inv -> {
            gatewayCalls.incrementAndGet();
            Thread.sleep(300); // long enough for the second request to arrive while the first is working
            return new CheckoutResult(true, "pay-" + paymentId, bookingNumber, new BigDecimal("100.00"), "TRY",
                    1, java.util.Map.of(String.valueOf(bookingId), "ptx-" + paymentId), null, null);
        });

        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<PaymentService.CallbackOutcome> first = CompletableFuture.supplyAsync(() -> {
            await(start);
            return paymentService.handleCallback(token);
        });
        CompletableFuture<PaymentService.CallbackOutcome> second = CompletableFuture.supplyAsync(() -> {
            await(start);
            return paymentService.handleCallback(token);
        });
        start.countDown();

        assertThat(first.get(20, TimeUnit.SECONDS).result()).isEqualTo("success");
        assertThat(second.get(20, TimeUnit.SECONDS).result()).isEqualTo("success");
        assertThat(gatewayCalls.get()).isEqualTo(1);
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
