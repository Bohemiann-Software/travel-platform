package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.service.gateway.model.FlightConditions;
import com.travelplatform.service.pricing.BookingPriceResolver;
import com.travelplatform.service.pricing.Quote;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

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
    private final BookingPriceResolver bookingPriceResolver;
    private final PackageCapacityService packageCapacityService;
    private final HotelService hotelService;
    private final FlightService flightService;
    private final FareConditionsLookup fareConditionsLookup;

    /**
     * Not @Transactional on purpose: if two requests pick the same booking number at the same moment, the
     * second insert fails on the unique constraint. Inside one outer transaction that failure would mark the
     * whole transaction rollback-only and the retry could not succeed; here each save is its own transaction.
     */
    public BookingResponse create(CreateBookingRequest request) {
        validateItemFields(request);
        validateDates(request);

        Long userId = currentUserProvider.currentUserId();
        // The price comes from the server side, once, so a retry cannot end up with a different one.
        Quote quote = bookingPriceResolver.quote(request);
        Long hotelId = resolveHotelId(request);
        FlightConditions fareRules = fareRulesFor(request);
        Map<String, Object> fareConditions = fareConditionsLookup.forBooking(request);
        for (int attempt = 0; attempt < MAX_NUMBER_ATTEMPTS; attempt++) {
            String number = bookingNumberGenerator.next();
            if (bookingRepository.existsByBookingNumber(number)) {
                continue;
            }
            try {
                return bookingMapper.toResponse(save(newBooking(request, hotelId, userId, number, quote, fareRules, fareConditions)));
            } catch (DataIntegrityViolationException e) {
                // Only a number taken in the meantime is worth a retry; any other constraint error is real.
                if (!bookingRepository.existsByBookingNumber(number)) {
                    throw e;
                }
            }
        }
        throw new IllegalStateException("Could not generate a unique booking number");
    }

    /**
     * A hotel booking made from a provider offer carries no local hotel id. Reviews, "my bookings" and the
     * recommendations all work on the local id, so the hotel is stored here from the snapshot (source, provider
     * id, name, city) and its id goes on the booking. If the snapshot is incomplete or the hotel cannot be
     * stored, the booking still goes through, only without a hotel id.
     */
    private Long resolveHotelId(CreateBookingRequest request) {
        if (request.getItemType() != BookingItemType.HOTEL || request.getHotelId() != null) {
            return request.getHotelId();
        }
        Map<String, Object> snapshot = request.getSnapshotDetails();
        String source = text(snapshot, "source", 30);
        String externalId = text(snapshot, "externalId", 100);
        String name = text(snapshot, "hotelName", 200);
        if (source == null || externalId == null || name == null) {
            return null;
        }
        String city = text(snapshot, "city", 100);
        // Two bookings of the same new hotel at the same moment: the second insert hits the unique key, and the
        // second attempt then finds the row the first one wrote. Each call is its own transaction.
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return hotelService.ensureStored(source, externalId, name, city).getId();
            } catch (DataIntegrityViolationException e) {
                log.debug("Hotel {}:{} was stored by a parallel request, reading it again", source, externalId);
            } catch (RuntimeException e) {
                log.warn("Could not store hotel {}:{} for a booking: {}", source, externalId, e.getMessage());
                return null;
            }
        }
        return null;
    }

    /** A non-blank text value of the snapshot, cut to the column length, or null. */
    private static String text(Map<String, Object> snapshot, String key, int maxLength) {
        if (snapshot == null || !(snapshot.get(key) instanceof String value) || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    /** A package booking is saved only if its departure still has seats. */
    private Booking save(Booking booking) {
        return booking.getItemType() == BookingItemType.PACKAGE
                ? packageCapacityService.saveIfSeatsLeft(booking)
                : bookingRepository.save(booking);
    }

    /**
     * What the provider says about refunds for a flight fare, asked once on the server so a refund never
     * depends on what the browser claims. Null when it cannot be found: the booking is still made, and
     * the refund then follows the one-day rule.
     */
    private FlightConditions fareRulesFor(CreateBookingRequest request) {
        if (request.getItemType() != BookingItemType.FLIGHT) {
            return null;
        }
        try {
            return flightService.findConditions(request.getExternalOfferId()).orElse(null);
        } catch (RuntimeException e) {
            log.warn("Could not read the fare rules of offer {}: {}", request.getExternalOfferId(), e.getMessage());
            return null;
        }
    }

    private Booking newBooking(CreateBookingRequest request, Long hotelId, Long userId, String bookingNumber,
                               Quote quote, FlightConditions fareRules,
                               Map<String, Object> fareConditions) {
        Instant now = Instant.now(clock);
        return Booking.builder()
                .bookingNumber(bookingNumber)
                .userId(userId)
                .itemType(request.getItemType())
                .hotelId(hotelId)
                .packageId(request.getPackageId())
                .startingOptionKey(request.getStartingOptionKey())
                .externalOfferId(request.getExternalOfferId())
                .status(BookingStatus.PENDING_PAYMENT)
                .travelerCount(request.getTravelerCount().shortValue())
                .serviceStartDate(request.getServiceStartDate())
                .serviceEndDate(request.getServiceEndDate())
                .totalAmount(quote.totalAmount())
                .currency(quote.currency())
                .snapshotDetails(request.getSnapshotDetails())
                .refundAllowed(fareRules == null ? null : fareRules.refundAllowed())
                .refundPenalty(fareRules == null ? null : fareRules.refundPenalty())
                .fareConditions(fareConditions)
                .expiresAt(now.plus(bookingProperties.getPaymentWindowMinutes(), ChronoUnit.MINUTES))
                .build();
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

    /**
     * The traveler cancels a booking that is still waiting for payment.
     * Transactional so that the status check and the change work on the same loaded copy: if a payment
     * confirms the booking in between, the version no longer matches and the cancel fails with 409.
     * Without it the transitioner would read the booking again and cancel the now paid one.
     */
    @Transactional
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
                BookingStatus.CONFIRMED, today());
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
        if (request.getItemType() != BookingItemType.PACKAGE && request.getStartingOptionKey() != null) {
            throw new BadRequestException("A starting option is only valid for a package booking");
        }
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
        LocalDate today = today();
        if (request.getServiceStartDate().isBefore(today)) {
            throw new BadRequestException("serviceStartDate cannot be in the past");
        }
        if (request.getServiceEndDate().isBefore(request.getServiceStartDate())) {
            throw new BadRequestException("serviceEndDate cannot be before serviceStartDate");
        }
        // A one-way flight starts and ends on the same day, a hotel stay cannot.
        if (request.getItemType() == BookingItemType.HOTEL
                && !request.getServiceEndDate().isAfter(request.getServiceStartDate())) {
            throw new BadRequestException("A hotel stay needs at least one night");
        }
    }

    /** Today's date in the service time zone (Istanbul), not UTC, so day boundaries match the traveler's day. */
    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneId.of(bookingProperties.getServiceZone())));
    }
}
