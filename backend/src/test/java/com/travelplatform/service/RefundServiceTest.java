package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.email.RefundEmailData;
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.PaymentGatewayException;
import com.travelplatform.service.gateway.model.RefundRequest;
import com.travelplatform.service.gateway.model.RefundResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final Long USER_ID = 7L;
    private static final Long BOOKING_ID = 42L;
    private static final Long PAYMENT_ID = 55L;
    private static final String BOOKING_NUMBER = "PRN-2HT6";

    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailService emailService;
    @Mock
    private PlatformTransactionManager transactionManager;

    private RefundService refundService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        refundService = new RefundService(paymentGateway, paymentRepository, bookingRepository, userRepository,
                emailService, Clock.fixed(NOW, ZoneOffset.UTC), new TransactionTemplate(transactionManager));

        Booking booking = Booking.builder().bookingNumber(BOOKING_NUMBER).userId(USER_ID)
                .status(BookingStatus.CANCELLED).build();
        booking.setId(BOOKING_ID);
        lenient().when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder()
                .email("ada@example.com").firstName("Ada").lastName("Demo").build()));
    }

    private Payment payment(PaymentStatus status) {
        Payment payment = Payment.builder()
                .bookingId(BOOKING_ID)
                .gateway("IYZICO")
                .token("tok-1")
                .paymentTransactionId("ptx-1")
                .amount(new BigDecimal("1250.50"))
                .currency("TRY")
                .status(status)
                .build();
        payment.setId(PAYMENT_ID);
        lenient().when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        return payment;
    }

    private void gatewayRefunds() {
        when(paymentGateway.refund(any(RefundRequest.class))).thenReturn(new RefundResult(true, "refund-1", null, null));
    }

    private RefundEmailData sentEmail() {
        ArgumentCaptor<RefundEmailData> captor = ArgumentCaptor.forClass(RefundEmailData.class);
        verify(emailService).sendRefund(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("refund of a SUCCEEDED payment asks the gateway for that item and amount, then marks it REFUNDED")
    void refund_success_marksRefunded() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        gatewayRefunds();

        refundService.refund(PAYMENT_ID);

        ArgumentCaptor<RefundRequest> request = ArgumentCaptor.forClass(RefundRequest.class);
        verify(paymentGateway).refund(request.capture());
        assertThat(request.getValue()).isEqualTo(
                new RefundRequest(BOOKING_NUMBER, "ptx-1", new BigDecimal("1250.50"), "TRY"));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getGatewayRefundId()).isEqualTo("refund-1");
        assertThat(payment.getRefundedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("a refunded payment sends the traveler the refund email")
    void refund_success_sendsRefundEmail() {
        payment(PaymentStatus.SUCCEEDED);
        gatewayRefunds();

        refundService.refund(PAYMENT_ID);

        RefundEmailData email = sentEmail();
        assertThat(email.succeeded()).isTrue();
        assertThat(email.bookingNumber()).isEqualTo(BOOKING_NUMBER);
        assertThat(email.recipientEmail()).isEqualTo(new EmailAddress("ada@example.com"));
        assertThat(email.firstName()).isEqualTo("Ada");
        assertThat(email.amount()).isEqualByComparingTo("1250.50");
        assertThat(email.currency()).isEqualTo("TRY");
    }

    @Test
    @DisplayName("a refund the gateway refuses leaves the payment REFUND_FAILED and tells the traveler")
    void refund_refused_marksRefundFailed() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        when(paymentGateway.refund(any(RefundRequest.class)))
                .thenReturn(new RefundResult(false, null, "5001", "refund amount is too high"));

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        assertThat(payment.getRefundedAt()).isNull();
        assertThat(payment.getGatewayRefundId()).isNull();
        assertThat(sentEmail().succeeded()).isFalse();
    }

    @Test
    @DisplayName("a gateway that cannot be reached leaves the payment REFUND_FAILED so an admin can retry")
    void refund_gatewayDown_marksRefundFailed() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        when(paymentGateway.refund(any(RefundRequest.class))).thenThrow(new PaymentGatewayException("down"));

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        assertThat(sentEmail().succeeded()).isFalse();
    }

    @Test
    @DisplayName("a payment that has no gateway transaction id cannot be refunded: REFUND_FAILED without a gateway call")
    void refund_withoutTransactionId_marksRefundFailed() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        payment.setPaymentTransactionId(null);

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        verify(paymentGateway, never()).refund(any());
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PENDING", "FAILED", "REFUND_PENDING", "REFUNDED", "REFUND_FAILED"})
    @DisplayName("a payment that is not SUCCEEDED is never refunded by refund(): no gateway call, no email")
    void refund_notSucceeded_doesNothing(PaymentStatus status) {
        Payment payment = payment(status);

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(status);
        verifyNoInteractions(paymentGateway, emailService);
    }

    @Test
    @DisplayName("claim moves SUCCEEDED to REFUND_PENDING without calling the gateway")
    void claim_succeeded_marksRefundPending() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);

        boolean claimed = refundService.claim(PAYMENT_ID, new BigDecimal("1250.50"));

        assertThat(claimed).isTrue();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verifyNoInteractions(paymentGateway);
    }

    @Test
    @DisplayName("claim of a payment that is not SUCCEEDED claims nothing")
    void claim_alreadyClaimed_returnsFalse() {
        Payment payment = payment(PaymentStatus.REFUND_PENDING);

        assertThat(refundService.claim(PAYMENT_ID, new BigDecimal("1250.50"))).isFalse();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
    }

    @Test
    @DisplayName("execute works on a claimed payment only, so a second execute does not refund twice")
    void execute_twice_callsTheGatewayOnce() {
        Payment payment = payment(PaymentStatus.REFUND_PENDING);
        gatewayRefunds();

        refundService.execute(PAYMENT_ID);
        refundService.execute(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(paymentGateway).refund(any(RefundRequest.class));
        verify(emailService).sendRefund(any());
    }

    @Test
    @DisplayName("a refund is still recorded when the traveler's user record is gone: no email, no error")
    void refund_userMissing_stillRecordsTheRefund() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        gatewayRefunds();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("retry of a REFUND_FAILED payment refunds it again")
    void retry_refundFailed_refunds() {
        Payment payment = payment(PaymentStatus.REFUND_FAILED);
        gatewayRefunds();

        refundService.retry(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getGatewayRefundId()).isEqualTo("refund-1");
    }

    @Test
    @DisplayName("a retry that fails again leaves the payment REFUND_FAILED")
    void retry_failsAgain_staysRefundFailed() {
        Payment payment = payment(PaymentStatus.REFUND_FAILED);
        when(paymentGateway.refund(any(RefundRequest.class))).thenThrow(new PaymentGatewayException("down"));

        refundService.retry(PAYMENT_ID);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PENDING", "SUCCEEDED", "FAILED", "REFUND_PENDING", "REFUNDED"})
    @DisplayName("retry of a payment that is not REFUND_FAILED is a 409 and calls nothing")
    void retry_wrongStatus_throwsInvalidState(PaymentStatus status) {
        payment(status);

        assertThatThrownBy(() -> refundService.retry(PAYMENT_ID)).isInstanceOf(InvalidBookingStateException.class);
        verifyNoInteractions(paymentGateway, emailService);
    }

    @Test
    @DisplayName("retry of an unknown payment is a 404")
    void retry_unknownPayment_throwsNotFound() {
        when(paymentRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> refundService.retry(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("claim stores the amount to give back, which may be less than what was paid")
    void claim_storesTheRefundAmount() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);

        refundService.claim(PAYMENT_ID, new BigDecimal("1000.00"));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(payment.getRefundAmount()).isEqualByComparingTo("1000.00");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"0", "-5.00", "1250.51"})
    @DisplayName("claim refuses an amount that is zero, negative or more than was paid")
    void claim_invalidAmount_isRejected(String amount) {
        Payment payment = payment(PaymentStatus.SUCCEEDED);

        assertThatThrownBy(() -> refundService.claim(PAYMENT_ID, new BigDecimal(amount)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("execute asks the gateway for the claimed amount only, and the email shows that amount")
    void execute_partialRefund_sendsTheClaimedAmount() {
        Payment payment = payment(PaymentStatus.REFUND_PENDING);
        payment.setRefundAmount(new BigDecimal("1000.00"));
        gatewayRefunds();

        refundService.execute(PAYMENT_ID);

        ArgumentCaptor<RefundRequest> request = ArgumentCaptor.forClass(RefundRequest.class);
        verify(paymentGateway).refund(request.capture());
        assertThat(request.getValue().amount()).isEqualByComparingTo("1000.00");
        assertThat(sentEmail().amount()).isEqualByComparingTo("1000.00");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    @DisplayName("refund() gives back the whole payment")
    void refund_wholePayment_storesThePaidAmountAsRefundAmount() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        gatewayRefunds();

        refundService.refund(PAYMENT_ID);

        assertThat(payment.getRefundAmount()).isEqualByComparingTo("1250.50");
    }

    @Test
    @DisplayName("a retry gives back the amount that was claimed the first time")
    void retry_keepsTheClaimedAmount() {
        Payment payment = payment(PaymentStatus.REFUND_FAILED);
        payment.setRefundAmount(new BigDecimal("1000.00"));
        gatewayRefunds();

        refundService.retry(PAYMENT_ID);

        ArgumentCaptor<RefundRequest> request = ArgumentCaptor.forClass(RefundRequest.class);
        verify(paymentGateway).refund(request.capture());
        assertThat(request.getValue().amount()).isEqualByComparingTo("1000.00");
    }
}
