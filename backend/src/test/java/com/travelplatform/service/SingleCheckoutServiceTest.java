package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.response.PaymentStartResponse;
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
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.model.BasketItem;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A flight and a stay paid on one checkout page: one payment row per booking, one token for both. */
@ExtendWith(MockitoExtension.class)
class SingleCheckoutServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Long USER_ID = 7L;
    private static final String TOKEN = "tok-both";

    @Mock private PaymentGateway paymentGateway;
    @Mock private BuyerInfoProvider buyerInfoProvider;
    @Mock private PaymentRepository paymentRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private CurrentUserProvider currentUserProvider;
    @Mock private BookingService bookingService;
    @Mock private RefundService refundService;
    @Mock private EmailService emailService;
    @Mock private PlatformTransactionManager transactionManager;

    private PaymentService paymentService;
    private Booking flight;
    private Booking stay;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        paymentService = new PaymentService(paymentGateway, buyerInfoProvider, new PaymentProperties(),
                paymentRepository, bookingRepository, userRepository, currentUserProvider, new PaymentMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC), bookingService, new TransactionTemplate(transactionManager),
                refundService, emailService);
        flight = booking(41L, "PRN-FLY111", "760.00");
        stay = booking(42L, "PRN-BED222", "147.48");
        lenient().when(currentUserProvider.currentUserId()).thenReturn(USER_ID);
        User user = User.builder().email("ada@example.com").firstName("Ada").lastName("Demo").build();
        user.setId(USER_ID);
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        for (Booking b : List.of(flight, stay)) {
            lenient().when(bookingRepository.findByIdAndUserId(b.getId(), USER_ID)).thenReturn(Optional.of(b));
            lenient().when(bookingRepository.findById(b.getId())).thenReturn(Optional.of(b));
        }
    }

    private Booking booking(Long id, String number, String total) {
        Booking b = Booking.builder().bookingNumber(number).userId(USER_ID).status(BookingStatus.PENDING_PAYMENT)
                .totalAmount(new BigDecimal(total)).currency("EUR").expiresAt(NOW.plusSeconds(600)).build();
        b.setId(id);
        return b;
    }

    private void givenGatewayOpens() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder()
                .email("ada@example.com").firstName("Ada").lastName("Demo").build()));
        when(buyerInfoProvider.buyerFor(any(User.class))).thenReturn(new BuyerInfo("7", "Ada", "Demo",
                "74300864791", "ada@example.com", "+905350000000", "Demo address 1", "Istanbul", "Turkey"));
        when(paymentGateway.name()).thenReturn("IYZICO");
        when(paymentGateway.initialize(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession(TOKEN, "https://pay.example.test/both"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** The two PENDING rows the gateway page was opened for. */
    private List<Payment> pendingRows() {
        List<Payment> rows = new ArrayList<>();
        long id = 55L;
        for (Booking b : List.of(flight, stay)) {
            Payment p = Payment.builder().bookingId(b.getId()).gateway("IYZICO").token(TOKEN)
                    .amount(b.getTotalAmount()).currency("EUR").status(PaymentStatus.PENDING).build();
            p.setId(id++);
            rows.add(p);
        }
        when(paymentRepository.findAllByToken(TOKEN)).thenReturn(rows);
        return rows;
    }

    private void givenGatewayAnswers(boolean success, String paidPrice, Map<String, String> transactionIds) {
        when(paymentGateway.retrieve(TOKEN, "PRN-FLY111")).thenReturn(new CheckoutResult(success, "pay-1",
                "PRN-FLY111", paidPrice == null ? null : new BigDecimal(paidPrice), "EUR", success ? 1 : null,
                transactionIds, null, null));
    }

    @Test
    @DisplayName("one checkout asks for the sum, with one basket item per booking")
    void start_twoBookings_oneCheckout() {
        givenGatewayOpens();

        PaymentStartResponse response = paymentService.start(List.of(41L, 42L));

        ArgumentCaptor<CheckoutRequest> request = ArgumentCaptor.forClass(CheckoutRequest.class);
        verify(paymentGateway, times(1)).initialize(request.capture());
        assertThat(request.getValue().price()).isEqualByComparingTo("907.48");
        assertThat(request.getValue().conversationId()).isEqualTo("PRN-FLY111");
        assertThat(request.getValue().items()).extracting(BasketItem::id).containsExactly("41", "42");
        assertThat(response.paymentPageUrl()).isEqualTo("https://pay.example.test/both");

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Payment::getToken).containsOnly(TOKEN);
        assertThat(saved.getAllValues()).extracting(p -> p.getAmount().toPlainString())
                .containsExactly("760.00", "147.48");
    }

    @Test
    @DisplayName("two currencies cannot be paid together")
    void start_mixedCurrencies_refused() {
        stay.setCurrency("TRY");

        assertThatThrownBy(() -> paymentService.start(List.of(41L, 42L)))
                .isInstanceOf(InvalidBookingStateException.class);
        verify(paymentGateway, never()).initialize(any());
    }

    @Test
    @DisplayName("an expired part stops the whole checkout")
    void start_oneExpired_nothingOpened() {
        stay.setExpiresAt(NOW.minusSeconds(1));

        assertThatThrownBy(() -> paymentService.start(List.of(41L, 42L)))
                .isInstanceOf(InvalidBookingStateException.class);
        verify(paymentGateway, never()).initialize(any());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("someone else's booking among them looks missing")
    void start_foreignBooking_notFound() {
        when(bookingRepository.findByIdAndUserId(42L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.start(List.of(41L, 42L)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(paymentGateway, never()).initialize(any());
    }

    @Test
    @DisplayName("one paid checkout settles both rows with their own transaction ids and confirms both")
    void callback_paid_confirmsBoth() {
        List<Payment> rows = pendingRows();
        givenGatewayAnswers(true, "907.48", Map.of("41", "ptx-fly", "42", "ptx-bed"));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(rows).extracting(Payment::getStatus).containsOnly(PaymentStatus.SUCCEEDED);
        assertThat(rows).extracting(Payment::getPaymentTransactionId).containsExactly("ptx-fly", "ptx-bed");
        verify(bookingService).confirm(41L);
        verify(bookingService).confirm(42L);
        verify(emailService, times(2)).sendPaymentReceipt(any());
        assertThat(outcome).isEqualTo(new PaymentService.CallbackOutcome("PRN-FLY111,PRN-BED222", "success"));
    }

    @Test
    @DisplayName("a paid price that is not the sum settles nothing")
    void callback_wrongSum_staysPending() {
        List<Payment> rows = pendingRows();
        givenGatewayAnswers(true, "760.00", Map.of("41", "ptx-fly", "42", "ptx-bed"));

        paymentService.handleCallback(TOKEN);

        assertThat(rows).extracting(Payment::getStatus).containsOnly(PaymentStatus.PENDING);
        verify(bookingService, never()).confirm(any());
    }

    @Test
    @DisplayName("an answer without a transaction id for one part settles nothing")
    void callback_missingItem_staysPending() {
        List<Payment> rows = pendingRows();
        givenGatewayAnswers(true, "907.48", Map.of("41", "ptx-fly"));

        paymentService.handleCallback(TOKEN);

        assertThat(rows).extracting(Payment::getStatus).containsOnly(PaymentStatus.PENDING);
        verify(bookingService, never()).confirm(any());
    }

    @Test
    @DisplayName("a declined card fails both rows")
    void callback_declined_failsBoth() {
        List<Payment> rows = pendingRows();
        givenGatewayAnswers(false, null, Map.of());

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        assertThat(rows).extracting(Payment::getStatus).containsOnly(PaymentStatus.FAILED);
        assertThat(outcome.result()).isEqualTo("failed");
    }

    @Test
    @DisplayName("a part that expired meanwhile is refunded alone and the other is confirmed")
    void callback_onePartExpired_refundsOnlyThatPart() {
        pendingRows();
        stay.setStatus(BookingStatus.EXPIRED);
        givenGatewayAnswers(true, "907.48", Map.of("41", "ptx-fly", "42", "ptx-bed"));

        PaymentService.CallbackOutcome outcome = paymentService.handleCallback(TOKEN);

        verify(bookingService).confirm(41L);
        verify(bookingService, never()).confirm(42L);
        verify(refundService).refund(56L);
        verify(refundService, never()).refund(55L);
        assertThat(outcome.result()).isEqualTo("failed");
    }
}
