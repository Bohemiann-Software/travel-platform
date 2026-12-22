package com.travelplatform.service;

import java.util.Map;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.response.PaymentResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.PaymentMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.email.PaymentEmailData;
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.PaymentGatewayException;
import com.travelplatform.service.gateway.model.CheckoutResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceCallbackTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Long USER_ID = 7L;
    private static final Long BOOKING_ID = 42L;
    private static final Long PAYMENT_ID = 55L;
    private static final String TOKEN = "secret-checkout-token";
    private static final String BOOKING_NUMBER = "PRN-2HT6";

    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private BuyerInfoProvider buyerInfoProvider;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CurrentUserProvider currentUserProvider;
    @Mock
    private BookingService bookingService;
    @Mock
    private RefundService refundService;
    @Mock
    private EmailService emailService;
    @Mock
    private PlatformTransactionManager transactionManager;

    private PaymentService paymentService;
    private Booking booking;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        paymentService = new PaymentService(paymentGateway, buyerInfoProvider, new PaymentProperties(),
                paymentRepository, bookingRepository, userRepository, currentUserProvider, new PaymentMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC), bookingService, new TransactionTemplate(transactionManager),
                refundService, emailService);

        booking = booking(BookingStatus.PENDING_PAYMENT);
        lenient().when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(currentUserProvider.currentUserId()).thenReturn(USER_ID);
        User user = User.builder().email("ada@example.com").firstName("Ada").lastName("Demo").build();
        user.setId(USER_ID);
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        logs = new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(PaymentService.class)).addAppender(logs);
    }

    @AfterEach
    void detachLogs() {
        ((Logger) LoggerFactory.getLogger(PaymentService.class)).detachAppender(logs);
    }

    private Booking booking(BookingStatus status) {
        Booking b = Booking.builder()
                .bookingNumber(BOOKING_NUMBER)
                .userId(USER_ID)
                .status(status)
                .totalAmount(new BigDecimal("1250.50"))
                .currency("TRY")
                .expiresAt(NOW.plusSeconds(600))
                .build();
        b.setId(BOOKING_ID);
        return b;
    }

    private Payment payment(PaymentStatus status) {
        Payment p = Payment.builder()
                .bookingId(BOOKING_ID)
                .gateway("IYZICO")
                .token(TOKEN)
                .amount(new BigDecimal("1250.50"))
                .currency("TRY")
                .status(status)
                .build();
        p.setId(PAYMENT_ID);
        lenient().when(paymentRepository.findAllByToken(TOKEN)).thenReturn(List.of(p));
        return p;
    }

    private static CheckoutResult paid() {
        return new CheckoutResult(true, "pay-1", BOOKING_NUMBER, new BigDecimal("1250.50"), "TRY", 1,
                Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null);
    }

    private void givenGatewayAnswers(CheckoutResult result) {
        when(paymentGateway.retrieve(TOKEN, BOOKING_NUMBER)).thenReturn(result);
    }

    @Test
    @DisplayName("a verified paid result marks the payment SUCCEEDED, confirms the booking once and reports success")
    void callback_success_confirmsBooking() {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.getGatewayPaymentId()).isEqualTo("pay-1");
        assertThat(payment.getPaymentTransactionId()).isEqualTo("ptx-1");
        assertThat(payment.getFraudStatus()).isEqualTo("1");
        assertThat(payment.getPaidAt()).isEqualTo(NOW);
        verify(paymentGateway).retrieve(TOKEN, BOOKING_NUMBER);
        verify(bookingService, times(1)).confirm(BOOKING_ID);
        ArgumentCaptor<PaymentEmailData> receiptCaptor = ArgumentCaptor.forClass(PaymentEmailData.class);
        verify(emailService, times(1)).sendPaymentReceipt(receiptCaptor.capture());
        PaymentEmailData receipt = receiptCaptor.getValue();
        assertThat(receipt.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(receipt.bookingNumber()).isEqualTo(BOOKING_NUMBER);
        assertThat(receipt.userId()).isEqualTo(USER_ID);
        assertThat(receipt.recipientEmail().value()).isEqualTo("ada@example.com");
        assertThat(receipt.firstName()).isEqualTo("Ada");
        assertThat(receipt.amount()).isEqualByComparingTo("1250.50");
        assertThat(receipt.currency()).isEqualTo("TRY");
        assertThat(receipt.paidAt()).isEqualTo(NOW);
        assertThat(receipt.paymentReference()).isEqualTo("pay-1");
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "success"));
    }

    @Test
    @DisplayName("a failed gateway result marks the payment FAILED and never confirms the booking")
    void callback_failedResult_marksFailed() {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(new CheckoutResult(false, null, BOOKING_NUMBER, null, null, null, Map.of(),
                "10051", "Card declined"));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(bookingService, never()).confirm(any());
        verifyNoInteractions(emailService);
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
    }

    @Test
    @DisplayName("a paid result that fraud screening rejected (-1) is FAILED")
    void callback_fraudRejected_marksFailed() {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(new CheckoutResult(true, "pay-1", BOOKING_NUMBER, new BigDecimal("1250.50"), "TRY",
                -1, Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(bookingService, never()).confirm(any());
        assertThat(outcome.result()).isEqualTo("failed");
    }

    @Test
    @DisplayName("a paid result still under fraud review (0) stays PENDING and does not confirm")
    void callback_fraudUnderReview_staysPending() {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(new CheckoutResult(true, "pay-1", BOOKING_NUMBER, new BigDecimal("1250.50"), "TRY",
                0, Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(bookingService, never()).confirm(any());
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "pending"));
    }

    @Test
    @DisplayName("a receipt email failure never blocks confirming the booking")
    void callback_receiptEmailThrows_stillConfirmsBooking() {
        payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());
        doThrow(new RuntimeException("mail down")).when(emailService).sendPaymentReceipt(any());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        verify(bookingService, times(1)).confirm(BOOKING_ID);
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "success"));
    }

    @Test
    @DisplayName("an unknown token is reported as failed, with no booking number and no gateway call")
    void callback_unknownToken_failed() {
        when(paymentRepository.findAllByToken("nope")).thenReturn(List.of());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback("nope");

        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(null, "failed"));
        verifyNoInteractions(paymentGateway, bookingService);
    }

    @Test
    @DisplayName("the same token twice asks the gateway once, confirms once and answers success both times")
    void callback_sameTokenTwice_isIdempotent() {
        payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());
        doAnswer(inv -> {
            booking.setStatus(BookingStatus.CONFIRMED);
            return null;
        }).when(bookingService).confirm(BOOKING_ID);

        PaymentService.CallbackOutcome first = paymentService.handleCallback(TOKEN);
        PaymentService.CallbackOutcome second = paymentService.handleCallback(TOKEN);

        assertThat(first.result()).isEqualTo("success");
        assertThat(second).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "success"));
        verify(paymentGateway, times(1)).retrieve(anyString(), anyString());
        verify(bookingService, times(1)).confirm(BOOKING_ID);
        verify(emailService, times(1)).sendPaymentReceipt(any());
    }

    @Test
    @DisplayName("a SUCCEEDED payment whose booking is still waiting retries the confirmation without the gateway")
    void callback_succeededButBookingStillPending_retriesConfirm() {
        payment(PaymentStatus.SUCCEEDED);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        verify(bookingService).confirm(BOOKING_ID);
        verifyNoInteractions(paymentGateway, emailService);
        assertThat(outcome.bookingNumber()).isEqualTo(BOOKING_NUMBER);
    }

    static Stream<CheckoutResult> mismatchingResults() {
        return Stream.of(
                new CheckoutResult(true, "pay-1", BOOKING_NUMBER, new BigDecimal("1.00"), "TRY", 1, Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null),
                new CheckoutResult(true, "pay-1", BOOKING_NUMBER, new BigDecimal("1250.50"), "USD", 1, Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null),
                new CheckoutResult(true, "pay-1", "PRN-OTHER", new BigDecimal("1250.50"), "TRY", 1, Map.of(String.valueOf(BOOKING_ID), "ptx-1"), null, null));
    }

    @ParameterizedTest
    @MethodSource("mismatchingResults")
    @DisplayName("a result with another amount, currency or booking number is not trusted: PENDING, no confirmation")
    void callback_resultDoesNotMatchStoredPayment_staysPending(CheckoutResult result) {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(result);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(bookingService, never()).confirm(any());
        assertThat(outcome.result()).isEqualTo("pending");
    }

    @Test
    @DisplayName("a gateway that cannot be reached leaves the payment PENDING")
    void callback_gatewayFails_staysPending() {
        Payment payment = payment(PaymentStatus.PENDING);
        when(paymentGateway.retrieve(TOKEN, BOOKING_NUMBER)).thenThrow(new PaymentGatewayException("timeout"));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(bookingService, never()).confirm(any());
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "pending"));
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"CANCELLED", "EXPIRED"})
    @DisplayName("money arrived for a booking that was cancelled or expired: payment SUCCEEDED, booking untouched, refund started, WARN")
    void callback_bookingNoLongerPayable_recordsPaymentAndWarns(BookingStatus status) {
        booking.setStatus(status);
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(bookingService, never()).confirm(any());
        verify(refundService).refund(PAYMENT_ID);
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
        assertThat(logs.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(BOOKING_NUMBER);
        });
        assertThat(logs.list).noneSatisfy(event ->
                assertThat(event.getFormattedMessage()).contains(TOKEN));
    }

    @Test
    @DisplayName("a second payment for a booking that is already CONFIRMED is recorded, the booking is left alone")
    void callback_bookingAlreadyConfirmed_recordsPaymentWithoutConfirming() {
        booking.setStatus(BookingStatus.CONFIRMED);
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(bookingService, never()).confirm(any());
        verify(refundService, never()).refund(any());
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "success"));
    }

    @Test
    @DisplayName("a second successful payment for a booking that is already paid is refunded; the booking stays CONFIRMED")
    void callback_paidTwice_refundsTheExtraPayment() {
        booking.setStatus(BookingStatus.CONFIRMED);
        Payment extra = payment(PaymentStatus.PENDING);
        Payment first = Payment.builder().bookingId(BOOKING_ID).gateway("IYZICO").token("other-token")
                .amount(new BigDecimal("1250.50")).currency("TRY").status(PaymentStatus.SUCCEEDED).build();
        first.setId(PAYMENT_ID + 1);
        first.setPaidAt(NOW.minusSeconds(60));
        when(paymentRepository.findByBookingId(BOOKING_ID)).thenReturn(java.util.List.of(first, extra));
        givenGatewayAnswers(paid());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        verify(refundService).refund(PAYMENT_ID);
        verify(refundService, never()).refund(PAYMENT_ID + 1);
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "success"));
    }

    @Test
    @DisplayName("a refund that cannot be started does not break the callback: the traveler still gets a normal answer")
    void callback_refundThrows_outcomeIsStillFailed() {
        booking.setStatus(BookingStatus.CANCELLED);
        payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());
        doThrow(new IllegalStateException("database down")).when(refundService).refund(PAYMENT_ID);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
    }

    static Stream<RuntimeException> confirmFailures() {
        return Stream.of(new OptimisticLockingFailureException("version changed"),
                new InvalidBookingStateException("Cannot change booking from EXPIRED to CONFIRMED"));
    }

    @ParameterizedTest
    @MethodSource("confirmFailures")
    @DisplayName("when the booking changed under us the payment stays SUCCEEDED and the outcome is failed")
    void callback_confirmFails_paymentStaysSucceeded(RuntimeException failure) {
        Payment payment = payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());
        doThrow(failure).when(bookingService).confirm(BOOKING_ID);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
        // The booking is still waiting for payment, so a repeated callback can confirm it: no refund yet.
        verify(refundService, never()).refund(any());
        assertThat(logs.list).anySatisfy(event -> assertThat(event.getLevel()).isEqualTo(Level.WARN));
    }

    @Test
    @DisplayName("when confirming fails because the booking became EXPIRED meanwhile, the payment is refunded")
    void callback_confirmFailsBookingExpired_refunds() {
        payment(PaymentStatus.PENDING);
        givenGatewayAnswers(paid());
        doAnswer(invocation -> {
            booking.setStatus(BookingStatus.EXPIRED);
            throw new InvalidBookingStateException("Cannot change booking from EXPIRED to CONFIRMED");
        }).when(bookingService).confirm(BOOKING_ID);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
        verify(refundService).refund(PAYMENT_ID);
    }

    @Test
    @DisplayName("an already FAILED payment answers failed without calling the gateway")
    void callback_alreadyFailed_failedWithoutGateway() {
        payment(PaymentStatus.FAILED);

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome(BOOKING_NUMBER, "failed"));
        verifyNoInteractions(paymentGateway, bookingService);
    }

    @Test
    @DisplayName("getById returns the caller's own payment without gateway details")
    void getById_owner_returnsPayment() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        payment.setPaidAt(NOW);
        when(paymentRepository.findById(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(bookingRepository.findByIdAndUserId(BOOKING_ID, USER_ID)).thenReturn(Optional.of(booking));

        PaymentResponse response = paymentService.getById(PAYMENT_ID);

        assertThat(response.id()).isEqualTo(PAYMENT_ID);
        assertThat(response.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(response.amount()).isEqualByComparingTo("1250.50");
        assertThat(response.currency()).isEqualTo("TRY");
        assertThat(response.paidAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("another user's payment is not found")
    void getById_otherUsersPayment_notFound() {
        Payment payment = payment(PaymentStatus.SUCCEEDED);
        when(paymentRepository.findById(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(bookingRepository.findByIdAndUserId(BOOKING_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getById(PAYMENT_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("a payment id that does not exist is not found")
    void getById_missing_notFound() {
        when(paymentRepository.findById(PAYMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getById(PAYMENT_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
