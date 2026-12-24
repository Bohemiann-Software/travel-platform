package com.travelplatform.dto.response;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminBookingResponse(long id, String bookingNumber, Long userId, String userEmail, BookingItemType itemType,
        BookingStatus status, LocalDate serviceStartDate, LocalDate serviceEndDate,
        BigDecimal totalAmount, String currency) {
    /** {@code userEmail} is null when the account has been deleted. */
    public AdminBookingResponse(Booking b, String userEmail) {
        this(b.getId(), b.getBookingNumber(), b.getUserId(), userEmail, b.getItemType(), b.getStatus(),
                b.getServiceStartDate(), b.getServiceEndDate(), b.getTotalAmount(), b.getCurrency());
    }
}
