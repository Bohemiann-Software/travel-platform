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
import com.travelplatform.service.gateway.PaymentGatewayException;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutSession;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceStartTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Long USER_ID = 7L;
    private static final Long BOOKING_ID = 42L;
    private static final String CALLBACK_URL = "https://api.example.test/api/v1/payments/iyzico/callback";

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

    private final BuyerInfo buyer = new BuyerInfo("7", "Ada", "Demo", "74300864791", "ada@example.com",
            "+905350000000", "Demo address 1", "Istanbul", "Turkey");

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        properties.setCallbackUrl(CALLBACK_URL);
        paymentService = new PaymentService(paymentGateway, buyerInfoProvider, properties, paymentRepository,
                bookingRepository, userRepository, currentUserProvider, new PaymentMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC), bookingService, new TransactionTemplate(transactionManager),
                refundService, emailService);

        lenient().when(currentUserProvider.currentUserId()).thenReturn(USER_ID);
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder()
                .email("ada@example.com").firstName("Ada").lastName("Demo").build()));
        lenient().when(buyerInfoProvider.buyerFor(any(User.class))).thenReturn(buyer);
        lenient().when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment saved = inv.getArgument(0);
            saved.setId(55L);
            return saved;
        });
    }

    private Booking booking(BookingStatus status, Instant expiresAt) {
        Booking booking = Booking.builder()
                .bookingNumber("PRN-2HT6")
                .userId(USER_ID)
                .status(status)
                .totalAmount(new BigDecimal("1250.50"))
                .currency("TRY")
                .expiresAt(expiresAt)
                .build();
        booking.setId(BOOKING_ID);
        return booking;
    }

    private void givenOwnBooking(Booking booking) {
        when(bookingRepository.findByIdAndUserId(BOOKING_ID, USER_ID)).thenReturn(Optional.of(booking));
    }

    private void givenGatewayOpens(String token) {
        when(paymentGateway.name()).thenReturn("IYZICO");
        when(paymentGateway.initialize(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession(token, "https://pay.example.test/" + token));
    }

    @Test
    @DisplayName("start returns the payment page and saves one PENDING payment with the booking's amount and currency")
    void start_success_savesPendingPayment() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW.plusSeconds(600)));
        givenGatewayOpens("tok-1");

        PaymentStartResponse response = paymentService.start(BOOKING_ID);

        assertThat(response.paymentId()).isEqualTo(55L);
        assertThat(response.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(response.paymentPageUrl()).isEqualTo("https://pay.example.test/tok-1");

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(saved.capture());
        Payment payment = saved.getValue();
        assertThat(payment.getBookingId()).isEqualTo(BOOKING_ID);
        assertThat(payment.getGateway()).isEqualTo("IYZICO");
        assertThat(payment.getToken()).isEqualTo("tok-1");
        assertThat(payment.getAmount()).isEqualByComparingTo("1250.50");
        assertThat(payment.getCurrency()).isEqualTo("TRY");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @DisplayName("start asks the gateway with the booking number, the stored price, our callback and the buyer")
    void start_buildsCheckoutRequestFromTheStoredBooking() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW.plusSeconds(600)));
        givenGatewayOpens("tok-1");

        paymentService.start(BOOKING_ID);

        ArgumentCaptor<CheckoutRequest> request = ArgumentCaptor.forClass(CheckoutRequest.class);
        verify(paymentGateway).initialize(request.capture());
        assertThat(request.getValue().conversationId()).isEqualTo("PRN-2HT6");
        assertThat(request.getValue().price()).isEqualByComparingTo("1250.50");
        assertThat(request.getValue().currency()).isEqualTo("TRY");
        assertThat(request.getValue().callbackUrl()).isEqualTo(CALLBACK_URL);
        assertThat(request.getValue().buyer()).isEqualTo(buyer);
    }

    @Test
    @DisplayName("another user's booking is not found and the gateway is never called")
    void start_otherUsersBooking_notFound() {
        when(bookingRepository.findByIdAndUserId(BOOKING_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.start(BOOKING_ID))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(paymentGateway);
        verify(paymentRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "PENDING_PAYMENT")
    @DisplayName("a booking that is not waiting for payment cannot be paid")
    void start_bookingNotWaitingForPayment_conflict(BookingStatus status) {
        givenOwnBooking(booking(status, NOW.plusSeconds(600)));

        assertThatThrownBy(() -> paymentService.start(BOOKING_ID))
                .isInstanceOf(InvalidBookingStateException.class);

        verifyNoInteractions(paymentGateway);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("a PENDING_PAYMENT booking whose window already ended cannot be paid")
    void start_windowEnded_conflict() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW.minusSeconds(1)));

        assertThatThrownBy(() -> paymentService.start(BOOKING_ID))
                .isInstanceOf(InvalidBookingStateException.class);

        verifyNoInteractions(paymentGateway);
    }

    @Test
    @DisplayName("a booking that expires exactly now is already too late")
    void start_expiresExactlyNow_conflict() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW));

        assertThatThrownBy(() -> paymentService.start(BOOKING_ID))
                .isInstanceOf(InvalidBookingStateException.class);

        verifyNoInteractions(paymentGateway);
    }

    @Test
    @DisplayName("when the gateway fails nothing is saved and the error reaches the caller")
    void start_gatewayFails_savesNothing() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW.plusSeconds(600)));
        when(paymentGateway.initialize(any(CheckoutRequest.class)))
                .thenThrow(new PaymentGatewayException("timeout"));

        assertThatThrownBy(() -> paymentService.start(BOOKING_ID))
                .isInstanceOf(PaymentGatewayException.class);

        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("starting twice makes two payments and leaves the first one untouched")
    void start_twice_twoPayments() {
        givenOwnBooking(booking(BookingStatus.PENDING_PAYMENT, NOW.plusSeconds(600)));
        when(paymentGateway.name()).thenReturn("IYZICO");
        when(paymentGateway.initialize(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession("tok-1", "https://pay.example.test/tok-1"))
                .thenReturn(new CheckoutSession("tok-2", "https://pay.example.test/tok-2"));

        paymentService.start(BOOKING_ID);
        paymentService.start(BOOKING_ID);

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(saved.capture());
        Payment first = saved.getAllValues().get(0);
        Payment second = saved.getAllValues().get(1);
        assertThat(first.getToken()).isEqualTo("tok-1");
        assertThat(first.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(second.getToken()).isEqualTo("tok-2");
        verify(paymentRepository, never()).findByBookingId(anyLong());
    }
}
