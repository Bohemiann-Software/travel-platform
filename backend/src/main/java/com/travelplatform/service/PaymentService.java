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
import com.travelplatform.service.gateway.PaymentGateway;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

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
}
