package com.travelplatform.service;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

/**
 * Gives paid money back through the gateway and records how it went.
 * A refund has two steps. {@link #claim} moves the payment to REFUND_PENDING inside a transaction that holds
 * the payment row, so only one caller gets it. {@link #execute} then talks to the gateway with no transaction
 * open and records the answer. A refund the gateway refuses or cannot answer ends as REFUND_FAILED, where an
 * admin can retry it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundService implements AdminRefundRetry {

    private final PaymentGateway paymentGateway;
    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    /**
     * What the gateway call needs, read while the payment row was held. {@code request} is null when the
     * payment cannot be refunded at all; it is then already REFUND_FAILED.
     */
    private record Prepared(RefundRequest request, Long bookingId, BigDecimal amount, String currency) {
    }

    /**
     * Claims a SUCCEEDED payment for a refund of {@code amount} (SUCCEEDED to REFUND_PENDING).
     * Joins the caller's transaction when there is one. False if the payment was not claimable.
     */
    public boolean claim(Long paymentId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The refund amount must be more than zero");
        }
        return claimFor(paymentId, amount);
    }

    /** Claims and executes a refund of the whole payment, for money that arrived for a booking that cannot use it. */
    public void refund(Long paymentId) {
        if (claimFor(paymentId, null)) {
            execute(paymentId);
        }
    }

    /** @param amount what to give back, or null for the whole payment */
    private boolean claimFor(Long paymentId, BigDecimal amount) {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));
            if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
                return false;
            }
            BigDecimal refundAmount = amount != null ? amount : payment.getAmount();
            if (refundAmount.compareTo(payment.getAmount()) > 0) {
                throw new IllegalArgumentException("The refund amount is more than the payment");
            }
            payment.setRefundAmount(refundAmount);
            payment.setStatus(PaymentStatus.REFUND_PENDING);
            return true;
        }));
    }

    /**
     * Asks the gateway for a claimed refund and records the answer. Does nothing for a payment that is not
     * REFUND_PENDING, so calling it twice never refunds twice.
     */
    public void execute(Long paymentId) {
        Prepared prepared = transactionTemplate.execute(status -> prepare(paymentId));
        if (prepared == null) {
            return;
        }
        if (prepared.request() == null) {
            notifyTraveler(prepared, false);
            return;
        }
        RefundResult result = askGateway(prepared.request());

        boolean recorded = Boolean.TRUE.equals(transactionTemplate.execute(status -> record(paymentId, result)));
        if (recorded) {
            notifyTraveler(prepared, result.success());
        }
    }

    @Override
    public void retry(long paymentId) {
        transactionTemplate.executeWithoutResult(status -> {
            Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));
            if (payment.getStatus() != PaymentStatus.REFUND_FAILED) {
                throw new InvalidBookingStateException("Only a refund that failed can be retried");
            }
            payment.setStatus(PaymentStatus.REFUND_PENDING);
        });
        execute(paymentId);
    }

    /** Inside a transaction. Null when the payment is not waiting for a refund. */
    private Prepared prepare(Long paymentId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElse(null);
        if (payment == null || payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            return null;
        }
        Booking booking = bookingRepository.findById(payment.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + payment.getBookingId()));
        BigDecimal amount = payment.getRefundAmount() != null ? payment.getRefundAmount() : payment.getAmount();
        if (payment.getPaymentTransactionId() == null) {
            log.error("Payment {} has no gateway transaction id, so it cannot be refunded", paymentId);
            payment.setStatus(PaymentStatus.REFUND_FAILED);
            return new Prepared(null, booking.getId(), amount, payment.getCurrency());
        }
        RefundRequest request = new RefundRequest(booking.getBookingNumber(), payment.getPaymentTransactionId(),
                amount, payment.getCurrency());
        return new Prepared(request, booking.getId(), amount, payment.getCurrency());
    }

    private RefundResult askGateway(RefundRequest request) {
        try {
            return paymentGateway.refund(request);
        } catch (PaymentGatewayException e) {
            log.warn("Refund for booking {} could not be completed: {}", request.conversationId(), e.getMessage());
            return new RefundResult(false, null, null, e.getMessage());
        }
    }

    /** Inside a transaction. False when the payment was settled by someone else in the meantime. */
    private boolean record(Long paymentId, RefundResult result) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElse(null);
        if (payment == null) {
            return false;
        }
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            return false;
        }
        if (result.success()) {
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setGatewayRefundId(result.refundId());
            payment.setRefundedAt(Instant.now(clock));
        } else {
            log.warn("Refund of payment {} was refused: {} {}", paymentId, result.errorCode(), result.errorMessage());
            payment.setStatus(PaymentStatus.REFUND_FAILED);
        }
        return true;
    }

    /** The refund email. Never throws: a mail problem must not undo a refund. */
    private void notifyTraveler(Prepared prepared, boolean succeeded) {
        try {
            Booking booking = bookingRepository.findById(prepared.bookingId()).orElse(null);
            var user = booking == null ? null : userRepository.findById(booking.getUserId()).orElse(null);
            if (user == null) {
                return;
            }
            emailService.sendRefund(new RefundEmailData(booking.getId(), booking.getBookingNumber(), user.getId(),
                    new EmailAddress(user.getEmail()), user.getFirstName(), prepared.amount(), prepared.currency(),
                    succeeded));
        } catch (RuntimeException e) {
            log.warn("The refund email for booking {} could not be sent: {}", prepared.bookingId(), e.getMessage());
        }
    }
}
