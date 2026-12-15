package com.travelplatform.dto.response;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminBookingResponse(long id, String bookingNumber, long userId, BookingItemType itemType,
        BookingStatus status, LocalDate serviceStartDate, LocalDate serviceEndDate,
        BigDecimal totalAmount, String currency) {
    public AdminBookingResponse(Booking b) {
        this(b.getId(), b.getBookingNumber(), b.getUserId(), b.getItemType(), b.getStatus(),
                b.getServiceStartDate(), b.getServiceEndDate(), b.getTotalAmount(), b.getCurrency());
    }
}
