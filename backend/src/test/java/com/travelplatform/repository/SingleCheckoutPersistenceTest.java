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

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@Import(JpaConfig.class)
class SingleCheckoutPersistenceTest {

    @Autowired
    private PaymentRepository paymentRepository;

    private Payment row(Long bookingId) {
        return Payment.builder().bookingId(bookingId).gateway("IYZICO").token("tok-both")
                .gatewayPaymentId("pay-1").amount(new BigDecimal("10.00")).currency("EUR")
                .status(PaymentStatus.SUCCEEDED).build();
    }

    @Test
    @DisplayName("two bookings share a checkout token and a gateway payment id, and are read back in order")
    void sharedToken_isStoredAndRead() {
        paymentRepository.saveAndFlush(row(41L));
        paymentRepository.saveAndFlush(row(42L));

        assertThat(paymentRepository.findAllByToken("tok-both"))
                .extracting(Payment::getBookingId).containsExactly(41L, 42L);
    }
}
