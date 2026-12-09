package com.travelplatform.repository;

import com.travelplatform.config.JpaConfig;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@Import(JpaConfig.class)
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    private Payment payment(Long bookingId, String token) {
        return Payment.builder()
                .bookingId(bookingId)
                .gateway("MOCK")
                .token(token)
                .amount(new BigDecimal("1500.00"))
                .currency("TRY")
                .status(PaymentStatus.PENDING)
                .build();
    }

    @Test
    @DisplayName("a saved payment is found by its token with all values")
    void findByToken_returnsThePayment() {
        paymentRepository.saveAndFlush(payment(5L, "tok-1"));

        Payment found = paymentRepository.findByToken("tok-1").orElseThrow();

        assertThat(found.getBookingId()).isEqualTo(5L);
        assertThat(found.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(found.getAmount()).isEqualByComparingTo("1500.00");
        assertThat(found.getCurrency()).isEqualTo("TRY");
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("an unknown token finds nothing")
    void findByToken_unknown_isEmpty() {
        assertThat(paymentRepository.findByToken("nope")).isEmpty();
    }

    @Test
    @DisplayName("findByBookingId returns every attempt of that booking and no other")
    void findByBookingId_returnsOnlyThatBooking() {
        paymentRepository.save(payment(5L, "tok-1"));
        paymentRepository.save(payment(5L, "tok-2"));
        paymentRepository.save(payment(6L, "tok-3"));
        paymentRepository.flush();

        List<Payment> found = paymentRepository.findByBookingId(5L);

        assertThat(found).extracting(Payment::getToken).containsExactlyInAnyOrder("tok-1", "tok-2");
    }
}
