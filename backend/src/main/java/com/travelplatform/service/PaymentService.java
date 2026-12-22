package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.request.IyzicoWebhookRequest;
import com.travelplatform.dto.response.PaymentResponse;
import com.travelplatform.dto.response.PaymentStartResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.EmailAddress;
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
import com.travelplatform.service.gateway.IyzicoSignature;
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.PaymentGatewayException;
import com.travelplatform.service.gateway.model.BasketItem;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
    private final EmailService emailService;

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

    /** One payment row as it stands when its transaction ends. */
    private record Settled(Long bookingId, String bookingNumber, Long paymentId, PaymentStatus status,
                           boolean newlySucceeded, BigDecimal amount, String currency,
                           Instant paidAt, String paymentReference) {
    }

    public PaymentStartResponse start(Long bookingId) {
        return start(List.of(bookingId));
    }

    /**
     * Opens one checkout page for bookings that are still waiting for payment and records a PENDING payment
     * for each, all with the same token. Nothing is opened unless every one of them can be paid.
     * Not @Transactional on purpose: no database transaction stays open while we wait for the gateway.
     * If the gateway fails nothing is saved, so a failed start leaves no trace.
     * The amounts and currency come from the stored bookings, never from the request.
     */
    public PaymentStartResponse start(List<Long> bookingIds) {
        Long userId = currentUserProvider.currentUserId();
        Instant now = Instant.now(clock);
        List<Booking> bookings = bookingIds.stream().distinct()
                .map(id -> payableBooking(id, userId, now))
                .toList();
        Booking first = bookings.get(0);
        if (bookings.stream().anyMatch(b -> !b.getCurrency().equals(first.getCurrency()))) {
            throw new InvalidBookingStateException("Bookings in different currencies cannot be paid together");
        }
        bookings.forEach(this::requireStillAvailable);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        List<BasketItem> items = bookings.stream()
                .map(b -> new BasketItem(String.valueOf(b.getId()), b.getBookingNumber(), b.getTotalAmount()))
                .toList();
        CheckoutSession session = paymentGateway.initialize(new CheckoutRequest(
                first.getBookingNumber(), first.getCurrency(), properties.getCallbackUrl(),
                String.valueOf(first.getId()), items, buyerInfoProvider.buyerFor(user)));

        List<Payment> payments = transactionTemplate.execute(status -> bookings.stream()
                .map(b -> paymentRepository.save(Payment.builder()
                        .bookingId(b.getId())
                        .gateway(paymentGateway.name())
                        .token(session.token())
                        .amount(b.getTotalAmount())
                        .currency(b.getCurrency())
                        .status(PaymentStatus.PENDING)
                        .build()))
                .toList());
        return paymentMapper.toStartResponse(payments.get(0), session.paymentPageUrl());
    }

    private Booking payableBooking(Long bookingId, Long userId, Instant now) {
        // Someone else's booking looks exactly like a missing one: the caller learns nothing about it.
        Booking booking = bookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || !booking.getExpiresAt().isAfter(now)) {
            throw new InvalidBookingStateException("Only bookings waiting for payment can be paid");
        }
        return booking;
    }

    private void requireStillAvailable(Booking booking) {
        if (availabilityChecker != null && availabilityTransitioner != null) {
            Optional<String> gone = availabilityChecker.unavailableReason(booking);
            if (gone.isPresent()) {
                availabilityTransitioner.apply(booking.getId(), BookingStatus.EXPIRED, gone.get());
                throw new InvalidBookingStateException(
                        "This booking can no longer be paid: the flight is not available any more");
            }
        }
    }

    /**
     * The gateway sent the traveler's browser back with the checkout token. Safe to call any number of
     * times for the same token, also at the same moment.
     * Step 1 settles the checkout's payments inside one transaction that holds a lock on their rows, so a
     * second call for the same token waits and then finds the answer already stored. Step 2 confirms each
     * booking after that transaction has ended, in the booking's own transaction.
     */
    public CallbackOutcome handleCallback(String token) {
        List<Settled> settled = transactionTemplate.execute(status -> settle(token));
        if (settled == null || settled.isEmpty()) {
            return new CallbackOutcome(null, "failed");
        }
        settled.stream().filter(Settled::newlySucceeded).forEach(this::notifyPaymentSucceeded);
        List<String> results = settled.stream()
                .map(row -> switch (row.status()) {
                    case SUCCEEDED -> confirmBooking(row);
                    case PENDING -> "pending";
                    default -> "failed";
                })
                .toList();
        String result = results.contains("pending") ? "pending"
                : results.contains("failed") ? "failed" : "success";
        String numbers = settled.stream().map(Settled::bookingNumber).collect(Collectors.joining(","));
        return new CallbackOutcome(numbers, result);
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

    /** Runs inside the transaction. Changes to the loaded payments are written when it commits. */
    private List<Settled> settle(String token) {
        List<Payment> payments = paymentRepository.findAllByToken(token);
        List<Booking> bookings = payments.stream()
                .map(p -> bookingRepository.findById(p.getBookingId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Booking not found with id: " + p.getBookingId())))
                .toList();

        List<PaymentStatus> statusesBefore = payments.stream().map(Payment::getStatus).toList();
        if (statusesBefore.contains(PaymentStatus.PENDING)) {
            askGatewayAndRecord(payments, bookings.get(0), token);
        }
        return IntStream.range(0, payments.size())
                .mapToObj(i -> {
                    Payment p = payments.get(i);
                    Booking b = bookings.get(i);
                    boolean newlySucceeded = statusesBefore.get(i) == PaymentStatus.PENDING
                            && p.getStatus() == PaymentStatus.SUCCEEDED;
                    String paymentReference = p.getGatewayPaymentId() != null && !p.getGatewayPaymentId().isBlank()
                            ? p.getGatewayPaymentId()
                            : String.valueOf(p.getId());
                    return new Settled(b.getId(), b.getBookingNumber(), p.getId(), p.getStatus(),
                            newlySucceeded, p.getAmount(), p.getCurrency(), p.getPaidAt(), paymentReference);
                })
                .toList();
    }

    /** The payment receipt email. Never throws: a mail problem must not interrupt booking confirmation. */
    private void notifyPaymentSucceeded(Settled settled) {
        try {
            Booking booking = bookingRepository.findById(settled.bookingId()).orElse(null);
            User user = booking == null ? null : userRepository.findById(booking.getUserId()).orElse(null);
            if (user == null) {
                return;
            }
            emailService.sendPaymentReceipt(new PaymentEmailData(
                    booking.getId(),
                    booking.getBookingNumber(),
                    user.getId(),
                    new EmailAddress(user.getEmail()),
                    user.getFirstName(),
                    BookingCancellationService.itemTitle(booking),
                    settled.amount(),
                    settled.currency(),
                    settled.paidAt(),
                    settled.paymentReference()));
        } catch (RuntimeException e) {
            log.warn("The payment receipt email for booking {} could not be sent: {}",
                    settled.bookingNumber(), e.getMessage());
        }
    }

    /** One checkout has one answer, so its payments are settled together. */
    private void askGatewayAndRecord(List<Payment> payments, Booking first, String token) {
        CheckoutResult result;
        try {
            result = paymentGateway.retrieve(token, first.getBookingNumber());
        } catch (PaymentGatewayException e) {
            // Could be a passing problem: the payments stay PENDING and the gateway can be asked again.
            log.warn("Gateway answer for payment {} (booking {}) unavailable: {}",
                    payments.get(0).getId(), first.getBookingNumber(), e.getMessage());
            return;
        }

        if (!result.success()) {
            payments.forEach(p -> p.setStatus(PaymentStatus.FAILED));
            return;
        }
        if (!matchesStoredPayments(result, payments, first)) {
            // Never confirm on an answer that is about something else than what we asked for.
            log.warn("Gateway answer for payment {} (booking {}) does not match the stored payment",
                    payments.get(0).getId(), first.getBookingNumber());
            return;
        }
        Integer fraudStatus = result.fraudStatus();
        if (fraudStatus != null && fraudStatus == -1) {
            payments.forEach(p -> {
                p.setStatus(PaymentStatus.FAILED);
                p.setFraudStatus(String.valueOf(fraudStatus));
            });
        } else if (fraudStatus != null && fraudStatus == 1) {
            Instant paidAt = Instant.now(clock);
            payments.forEach(p -> {
                p.setStatus(PaymentStatus.SUCCEEDED);
                p.setGatewayPaymentId(result.paymentId());
                p.setPaymentTransactionId(result.transactionIdsByItem().get(String.valueOf(p.getBookingId())));
                p.setFraudStatus(String.valueOf(fraudStatus));
                p.setPaidAt(paidAt);
            });
        }
        // Under fraud review (0) or no fraud answer: stays PENDING until the gateway decides.
    }

    private static boolean matchesStoredPayments(CheckoutResult result, List<Payment> payments, Booking first) {
        BigDecimal total = payments.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return first.getBookingNumber().equals(result.conversationId())
                && result.paidPrice() != null
                && total.compareTo(result.paidPrice()) == 0
                && payments.stream().allMatch(p -> p.getCurrency().equals(result.currency()))
                // without its own transaction id a part could never be refunded
                && (payments.size() == 1 || payments.stream()
                        .allMatch(p -> result.transactionIdsByItem().containsKey(String.valueOf(p.getBookingId()))));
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
