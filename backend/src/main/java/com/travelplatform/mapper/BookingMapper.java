package com.travelplatform.mapper;

import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import org.springframework.stereotype.Component;

@Component
public class BookingMapper {

    public BookingResponse toResponse(Booking booking) {
        return BookingResponse.builder()
                .id(booking.getId())
                .bookingNumber(booking.getBookingNumber())
                .itemType(booking.getItemType())
                .hotelId(booking.getHotelId())
                .packageId(booking.getPackageId())
                .externalOfferId(booking.getExternalOfferId())
                .status(booking.getStatus())
                .travelerCount(booking.getTravelerCount())
                .serviceStartDate(booking.getServiceStartDate())
                .serviceEndDate(booking.getServiceEndDate())
                .totalAmount(booking.getTotalAmount())
                .currency(booking.getCurrency())
                .snapshotDetails(booking.getSnapshotDetails())
                .fareConditions(booking.getFareConditions())
                .expiresAt(booking.getExpiresAt())
                .cancelledAt(booking.getCancelledAt())
                .statusReason(booking.getStatusReason())
                .createdAt(booking.getCreatedAt())
                .build();
    }
}
