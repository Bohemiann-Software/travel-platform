package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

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
