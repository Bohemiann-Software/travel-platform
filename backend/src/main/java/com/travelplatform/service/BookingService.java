package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    private static final int MAX_NUMBER_ATTEMPTS = 3;

    private final BookingRepository bookingRepository;
    private final BookingTransitioner bookingTransitioner;
    private final BookingMapper bookingMapper;
    private final CurrentUserProvider currentUserProvider;
    private final BookingNumberGenerator bookingNumberGenerator;
    private final BookingProperties bookingProperties;
    private final Clock clock;

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        validateItemFields(request);
        validateDates(request);

        Instant now = Instant.now(clock);
        Booking booking = Booking.builder()
                .bookingNumber(newUniqueBookingNumber())
                .userId(currentUserProvider.currentUserId())
                .itemType(request.getItemType())
                .hotelId(request.getHotelId())
                .packageId(request.getPackageId())
                .externalOfferId(request.getExternalOfferId())
                .status(BookingStatus.PENDING_PAYMENT)
                .travelerCount(request.getTravelerCount().shortValue())
                .serviceStartDate(request.getServiceStartDate())
                .serviceEndDate(request.getServiceEndDate())
                .totalAmount(request.getTotalAmount())
                .currency(request.getCurrency())
                .snapshotDetails(request.getSnapshotDetails())
                .expiresAt(now.plus(bookingProperties.getPaymentWindowMinutes(), ChronoUnit.MINUTES))
                .build();

        return bookingMapper.toResponse(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public BookingResponse getById(Long id) {
        Booking booking = bookingRepository.findByIdAndUserId(id, currentUserProvider.currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));
        return bookingMapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> listForCurrentUser() {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(currentUserProvider.currentUserId())
                .stream()
                .map(bookingMapper::toResponse)
                .toList();
    }

    /** The traveler cancels a booking that is still waiting for payment. */
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdAndUserId(id, currentUserProvider.currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + id));

        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            // A CONFIRMED booking is already paid. Cancelling it needs a refund, which comes with
            // the payment work (WBS-7.2): the refund call will be added here, and this check relaxed.
            throw new InvalidBookingStateException("Only bookings waiting for payment can be cancelled");
        }
        return bookingMapper.toResponse(bookingTransitioner.apply(id, BookingStatus.CANCELLED));
    }

    /** Internal use only (no endpoint): the payment webhook calls this when a payment succeeded. */
    public void confirm(Long bookingId) {
        bookingTransitioner.apply(bookingId, BookingStatus.CONFIRMED);
    }

    /** Expires PENDING_PAYMENT bookings whose payment window ended. Returns how many were changed. */
    public int expireOverdue() {
        List<Long> ids = bookingRepository.findIdsByStatusAndExpiresAtLessThanEqual(
                BookingStatus.PENDING_PAYMENT, Instant.now(clock));
        return transitionAll(ids, BookingStatus.EXPIRED);
    }

    /** Completes CONFIRMED bookings whose service ended before today. Returns how many were changed. */
    public int completeFinished() {
        List<Long> ids = bookingRepository.findIdsByStatusAndServiceEndDateBefore(
                BookingStatus.CONFIRMED, LocalDate.now(clock));
        return transitionAll(ids, BookingStatus.COMPLETED);
    }

    /**
     * Not transactional on purpose: each booking changes in its own transaction (BookingTransitioner),
     * so one failure does not roll back the others. A booking that changed in the meantime
     * (for example paid while we were expiring it) is skipped.
     */
    private int transitionAll(List<Long> ids, BookingStatus target) {
        int changed = 0;
        for (Long id : ids) {
            try {
                bookingTransitioner.apply(id, target);
                changed++;
            } catch (OptimisticLockingFailureException | InvalidBookingStateException e) {
                log.warn("Skipped booking {} while moving it to {}: {}", id, target, e.getMessage());
            }
        }
        return changed;
    }

    /** Flight needs an external offer; hotel needs a hotel id or an external offer; package needs a package id. */
    private void validateItemFields(CreateBookingRequest request) {
        boolean hasHotel = request.getHotelId() != null;
        boolean hasPackage = request.getPackageId() != null;
        boolean hasOffer = request.getExternalOfferId() != null && !request.getExternalOfferId().isBlank();

        switch (request.getItemType()) {
            case FLIGHT -> {
                if (!hasOffer) {
                    throw new BadRequestException("A flight booking needs an externalOfferId");
                }
                if (hasHotel || hasPackage) {
                    throw new BadRequestException("A flight booking cannot have a hotelId or packageId");
                }
            }
            case HOTEL -> {
                if (!hasHotel && !hasOffer) {
                    throw new BadRequestException("A hotel booking needs a hotelId or an externalOfferId");
                }
                if (hasPackage) {
                    throw new BadRequestException("A hotel booking cannot have a packageId");
                }
            }
            case PACKAGE -> {
                if (!hasPackage) {
                    throw new BadRequestException("A package booking needs a packageId");
                }
                if (hasHotel || hasOffer) {
                    throw new BadRequestException("A package booking cannot have a hotelId or externalOfferId");
                }
            }
        }
    }

    private void validateDates(CreateBookingRequest request) {
        LocalDate today = LocalDate.now(clock);
        if (request.getServiceStartDate().isBefore(today)) {
            throw new BadRequestException("serviceStartDate cannot be in the past");
        }
        if (request.getServiceEndDate().isBefore(request.getServiceStartDate())) {
            throw new BadRequestException("serviceEndDate cannot be before serviceStartDate");
        }
    }

    private String newUniqueBookingNumber() {
        for (int attempt = 0; attempt < MAX_NUMBER_ATTEMPTS; attempt++) {
            String number = bookingNumberGenerator.next();
            if (!bookingRepository.existsByBookingNumber(number)) {
                return number;
            }
        }
        throw new IllegalStateException("Could not generate a unique booking number");
    }
}
