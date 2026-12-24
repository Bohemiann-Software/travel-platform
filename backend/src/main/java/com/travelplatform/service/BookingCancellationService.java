package com.travelplatform.service;

import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.dto.response.CancellationPreviewResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.BookingEmailData;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.service.email.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The traveler cancels a booking and gets the cancellation email. An unpaid one just ends. A paid one is cancelled and refunded when the
 * refund policy allows it: the booking is cancelled and the refund claimed in one transaction, and the gateway
 * is asked only after that transaction has ended, so no database transaction waits for the gateway.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingCancellationService {

    private final BookingService bookingService;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final BookingTransitioner bookingTransitioner;
    private final BookingMapper bookingMapper;
    private final CurrentUserProvider currentUserProvider;
    private final RefundPolicy refundPolicy;
    private final RefundService refundService;
    private final TransactionTemplate transactionTemplate;

    /** What cancelling would do, for the dialog that asks the traveler to confirm. Changes nothing. */
    public CancellationPreviewResponse preview(Long bookingId) {
        Booking booking = ownBooking(bookingId);
        String currency = booking.getCurrency();
        return switch (booking.getStatus()) {
            case PENDING_PAYMENT -> new CancellationPreviewResponse(true, false, BigDecimal.ZERO, currency);
            case CONFIRMED -> {
                Optional<Payment> payment = paidPayment(bookingId);
                if (payment.isEmpty()) {
                    yield new CancellationPreviewResponse(false, false, BigDecimal.ZERO, currency);
                }
                RefundDecision decision = refundPolicy.assess(booking, payment.get().getAmount());
                yield new CancellationPreviewResponse(decision.cancellable(), true, decision.refundAmount(),
                        currency);
            }
            default -> new CancellationPreviewResponse(false, false, BigDecimal.ZERO, currency);
        };
    }

    public BookingResponse cancel(Long bookingId) {
        Booking booking = ownBooking(bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            BookingResponse response = bookingService.cancel(bookingId);
            notifyCancelled(booking, BigDecimal.ZERO);
            return response;
        }

        Payment payment = paidPayment(bookingId)
                .orElseThrow(() -> new InvalidBookingStateException("This booking has no payment to refund"));
        RefundDecision decision = refundPolicy.assess(booking, payment.getAmount());
        if (!decision.cancellable()) {
            throw new InvalidBookingStateException("This booking can no longer be cancelled");
        }

        return bookingMapper.toResponse(cancelPaid(bookingId, payment, decision.refundAmount()));
    }

    /**
     * An administrator cancels any open booking. The traveler's refund rules do not apply: whatever was paid
     * goes back in full.
     */
    public void cancelByAdmin(Long bookingId) {
        Booking booking = anyBooking(bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            notifyCancelled(bookingTransitioner.apply(bookingId, BookingStatus.CANCELLED), BigDecimal.ZERO);
            return;
        }
        Payment payment = paidPayment(bookingId)
                .orElseThrow(() -> new InvalidBookingStateException("This booking has no payment to refund"));
        cancelPaid(bookingId, payment, payment.getAmount());
    }

    private Booking cancelPaid(Long bookingId, Payment payment, BigDecimal refundAmount) {
        boolean refundDue = refundAmount.signum() > 0;
        Booking cancelled = transactionTemplate.execute(status -> {
            Booking changed = bookingTransitioner.apply(bookingId, BookingStatus.CANCELLED);
            if (refundDue && !refundService.claim(payment.getId(), refundAmount)) {
                log.warn("Payment {} of booking {} could not be claimed for a refund", payment.getId(),
                        changed.getBookingNumber());
            }
            return changed;
        });
        notifyCancelled(cancelled, refundDue ? refundAmount : BigDecimal.ZERO);
        if (refundDue) {
            refundService.execute(payment.getId());
        }
        return cancelled;
    }

    private Booking anyBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
    }

    private Booking ownBooking(Long bookingId) {
        return bookingRepository.findByIdAndUserId(bookingId, currentUserProvider.currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
    }

    private Optional<Payment> paidPayment(Long bookingId) {
        return paymentRepository.findByBookingId(bookingId).stream()
                .filter(p -> p.getStatus() == PaymentStatus.SUCCEEDED)
                .max(Comparator.comparing(Payment::getId));
    }

    /**
     * The cancellation email. When money goes back, the amount in it is the refund, not the price paid, so the
     * traveler sees what to expect. Never throws: a mail problem must not undo a cancellation.
     */
    private void notifyCancelled(Booking booking, BigDecimal refundAmount) {
        try {
            User user = userRepository.findById(booking.getUserId()).orElse(null);
            if (user == null) {
                return;
            }
            boolean refundRequested = refundAmount.signum() > 0;
            emailService.sendCancellation(new BookingEmailData(booking.getId(), booking.getBookingNumber(),
                    user.getId(), new EmailAddress(user.getEmail()), user.getFirstName(), itemTitle(booking),
                    booking.getServiceStartDate(), booking.getServiceEndDate(), booking.getTravelerCount(),
                    refundRequested ? refundAmount : booking.getTotalAmount(), booking.getCurrency()),
                    refundRequested);
        } catch (RuntimeException e) {
            log.warn("The cancellation email for booking {} could not be sent: {}", booking.getBookingNumber(),
                    e.getMessage());
        }
    }

    static String itemTitle(Booking booking) {
        Map<String, Object> snapshot = booking.getSnapshotDetails();
        for (String key : List.of("packageTitle", "hotelName")) {
            if (snapshot != null && snapshot.get(key) instanceof String title && !title.isBlank()) {
                return title;
            }
        }
        if (booking.getItemType() == null) {
            return "Travel booking";
        }
        return switch (booking.getItemType()) {
            case HOTEL -> "Hotel booking";
            case FLIGHT -> "Flight booking";
            case PACKAGE -> "Package booking";
        };
    }
}
