package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.request.IyzicoWebhookRequest;
import com.travelplatform.dto.response.PaymentResponse;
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
import com.travelplatform.service.gateway.IyzicoSignature;
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.PaymentGatewayException;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentGateway paymentGateway;
    private final BuyerInfoProvider buyerInfoProvider;
    private final PaymentProperties properties;
    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;
    private final PaymentMapper paymentMapper;
    private final Clock clock;
    private final BookingService bookingService;
    private final TransactionTemplate transactionTemplate;
    private final RefundService refundService;

    /** Optional: without it (a plain unit test) payments start without the availability re-check. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BookingAvailabilityChecker availabilityChecker;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BookingTransitioner availabilityTransitioner;

    /**
     * What the traveler's browser is told after the callback. {@code result} is {@code success},
     * {@code failed} or {@code pending}; {@code bookingNumber} is null when the token is unknown.
     */
    public record CallbackOutcome(String bookingNumber, String result) {
    }

    /** The payment as it stands when its transaction ends. */
    private record Settled(Long bookingId, String bookingNumber, Long paymentId, PaymentStatus status) {
    }

    /**
     * Opens a checkout page for a booking that is still waiting for payment and records a PENDING payment.
     * Not @Transactional on purpose: no database transaction stays open while we wait for the gateway.
     * If the gateway fails nothing is saved, so a failed start leaves no trace.
     * The amount and currency come from the stored booking, never from the request.
     */
    public PaymentStartResponse start(Long bookingId) {
        Long userId = currentUserProvider.currentUserId();
        // Someone else's booking looks exactly like a missing one: the caller learns nothing about it.
        Booking booking = bookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        Instant now = Instant.now(clock);
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || !booking.getExpiresAt().isAfter(now)) {
            throw new InvalidBookingStateException("Only bookings waiting for payment can be paid");
        }

        if (availabilityChecker != null && availabilityTransitioner != null) {
            Optional<String> gone = availabilityChecker.unavailableReason(booking);
            if (gone.isPresent()) {
                availabilityTransitioner.apply(booking.getId(), BookingStatus.EXPIRED, gone.get());
                throw new InvalidBookingStateException(
                        "This booking can no longer be paid: the flight is not available any more");
            }
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        CheckoutSession session = paymentGateway.initialize(new CheckoutRequest(
                booking.getBookingNumber(), booking.getTotalAmount(), booking.getCurrency(),
                properties.getCallbackUrl(), String.valueOf(booking.getId()), booking.getBookingNumber(),
                buyerInfoProvider.buyerFor(user)));

        Payment payment = paymentRepository.save(Payment.builder()
                .bookingId(booking.getId())
                .gateway(paymentGateway.name())
                .token(session.token())
                .amount(booking.getTotalAmount())
                .currency(booking.getCurrency())
                .status(PaymentStatus.PENDING)
                .build());
        return paymentMapper.toStartResponse(payment, session.paymentPageUrl());
    }

    /**
     * The gateway sent the traveler's browser back with the checkout token. Safe to call any number of
     * times for the same token, also at the same moment.
     * Step 1 settles the payment inside one transaction that holds a lock on the payment row, so a second
     * call for the same token waits and then finds the answer already stored. Step 2 confirms the booking
     * after that transaction has ended, in the booking's own transaction.
     */
    public CallbackOutcome handleCallback(String token) {
        Settled settled = transactionTemplate.execute(status -> settle(token));
        if (settled == null) {
            return new CallbackOutcome(null, "failed");
        }
        String result = switch (settled.status()) {
            case SUCCEEDED -> confirmBooking(settled);
            case PENDING -> "pending";
            default -> "failed";
        };
        return new CallbackOutcome(settled.bookingNumber(), result);
    }

    /** True when the webhook carries a valid iyzico V3 signature made with our secret key. */
    public boolean isAuthenticWebhook(IyzicoWebhookRequest request, String signature) {
        String secretKey = properties.getIyzico().getSecretKey();
        if (signature == null || signature.isBlank() || secretKey == null || secretKey.isBlank()) {
            // Without a secret key (the mock gateway) nothing can be proven, so nothing is accepted.
            return false;
        }
        String expected = IyzicoSignature.webhookSignature(secretKey, orEmpty(request.iyziEventType()),
                orEmpty(request.paymentId()), request.token(), orEmpty(request.paymentConversationId()),
                orEmpty(request.status()));
        return IyzicoSignature.matches(expected, signature);
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * The gateway says something happened to a checkout. Same effect as the traveler's browser coming back:
     * we ask the gateway for the result and settle the payment. Safe to repeat.
     */
    public void handleWebhook(String token) {
        CallbackOutcome outcome = handleCallback(token);
        log.info("Webhook settled the checkout of booking {}: {}", outcome.bookingNumber(), outcome.result());
    }

    /** Owner only, through the payment's booking. Anyone else gets "not found". */
    public PaymentResponse getById(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));
        bookingRepository.findByIdAndUserId(payment.getBookingId(), currentUserProvider.currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));
        return paymentMapper.toResponse(payment);
    }

    /** Runs inside the transaction. Changes to the loaded payment are written when it commits. */
    private Settled settle(String token) {
        Payment payment = paymentRepository.findByToken(token).orElse(null);
        if (payment == null) {
            return null;
        }
        Booking booking = bookingRepository.findById(payment.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + payment.getBookingId()));

        if (payment.getStatus() == PaymentStatus.PENDING) {
            askGatewayAndRecord(payment, booking, token);
        }
        return new Settled(booking.getId(), booking.getBookingNumber(), payment.getId(), payment.getStatus());
    }

    private void askGatewayAndRecord(Payment payment, Booking booking, String token) {
        CheckoutResult result;
        try {
            result = paymentGateway.retrieve(token, booking.getBookingNumber());
        } catch (PaymentGatewayException e) {
            // Could be a passing problem: the payment stays PENDING and the gateway can be asked again.
            log.warn("Gateway answer for payment {} (booking {}) unavailable: {}",
                    payment.getId(), booking.getBookingNumber(), e.getMessage());
            return;
        }

        if (!result.success()) {
            payment.setStatus(PaymentStatus.FAILED);
            return;
        }
        if (!matchesStoredPayment(result, payment, booking)) {
            // Never confirm on an answer that is about something else than what we asked for.
            log.warn("Gateway answer for payment {} (booking {}) does not match the stored payment",
                    payment.getId(), booking.getBookingNumber());
            return;
        }
        Integer fraudStatus = result.fraudStatus();
        if (fraudStatus != null && fraudStatus == -1) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFraudStatus(String.valueOf(fraudStatus));
        } else if (fraudStatus != null && fraudStatus == 1) {
            payment.setStatus(PaymentStatus.SUCCEEDED);
            payment.setGatewayPaymentId(result.paymentId());
            payment.setPaymentTransactionId(result.paymentTransactionId());
            payment.setFraudStatus(String.valueOf(fraudStatus));
            payment.setPaidAt(Instant.now(clock));
        }
        // Under fraud review (0) or no fraud answer: stays PENDING until the gateway decides.
    }

    private static boolean matchesStoredPayment(CheckoutResult result, Payment payment, Booking booking) {
        return booking.getBookingNumber().equals(result.conversationId())
                && result.paidPrice() != null
                && payment.getAmount().compareTo(result.paidPrice()) == 0
                && payment.getCurrency().equals(result.currency());
    }

    /** The money is in. Confirm the booking if it is still waiting; if it cannot use the money, give it back. */
    private String confirmBooking(Settled settled) {
        Booking booking = bookingRepository.findById(settled.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + settled.bookingId()));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            refundIfPaidTwice(settled);
            return "success";
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            log.warn("Payment {} succeeded but booking {} is {}: refunding it",
                    settled.paymentId(), settled.bookingNumber(), booking.getStatus());
            refundQuietly(settled.paymentId());
            return "failed";
        }
        try {
            bookingService.confirm(settled.bookingId());
            return "success";
        } catch (InvalidBookingStateException | OptimisticLockingFailureException e) {
            // Someone changed the booking at the same moment. If it ended up CONFIRMED, that is fine.
            Booking current = bookingRepository.findById(settled.bookingId()).orElse(booking);
            if (current.getStatus() == BookingStatus.CONFIRMED) {
                return "success";
            }
            log.warn("Payment {} succeeded but booking {} could not be confirmed (now {})",
                    settled.paymentId(), settled.bookingNumber(), current.getStatus());
            if (current.getStatus() != BookingStatus.PENDING_PAYMENT) {
                // It can never be confirmed now. If it is still waiting, a repeated callback may confirm it.
                refundQuietly(settled.paymentId());
            }
            return "failed";
        }
    }

    /**
     * The booking was already confirmed: fine for a repeated callback, a refund case for a second payment.
     * The extra payment is the one that was paid later; the first one is never touched.
     */
    private void refundIfPaidTwice(Settled settled) {
        List<Payment> payments = paymentRepository.findByBookingId(settled.bookingId());
        Payment current = payments.stream().filter(p -> p.getId().equals(settled.paymentId())).findFirst().orElse(null);
        if (current == null || current.getPaidAt() == null) {
            return;
        }
        boolean paidEarlierElsewhere = payments.stream()
                .filter(p -> !p.getId().equals(current.getId()) && p.getPaidAt() != null)
                .filter(p -> p.getStatus() != PaymentStatus.PENDING && p.getStatus() != PaymentStatus.FAILED)
                .anyMatch(p -> p.getPaidAt().isBefore(current.getPaidAt())
                        || (p.getPaidAt().equals(current.getPaidAt()) && p.getId() < current.getId()));
        if (paidEarlierElsewhere) {
            log.warn("Booking {} was paid twice (payment {} is the extra one): refunding it",
                    settled.bookingNumber(), settled.paymentId());
            refundQuietly(settled.paymentId());
        }
    }

    /** A refund that cannot be started is logged and left for an admin; the traveler still gets an answer. */
    private void refundQuietly(Long paymentId) {
        try {
            refundService.refund(paymentId);
        } catch (RuntimeException e) {
            log.error("The refund of payment {} could not be started: {}", paymentId, e.getMessage());
        }
    }
}
