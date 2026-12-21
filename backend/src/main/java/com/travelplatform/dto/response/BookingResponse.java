package com.travelplatform.dto.response;

import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/** A booking as returned by the API. */
@Getter
@Builder
public class BookingResponse {

    private Long id;
    private String bookingNumber;
    private BookingItemType itemType;
    private Long hotelId;
    private Long packageId;
    private String externalOfferId;
    private BookingStatus status;
    private short travelerCount;
    private LocalDate serviceStartDate;
    private LocalDate serviceEndDate;
    private BigDecimal totalAmount;
    private String currency;
    private Map<String, Object> snapshotDetails;
    private Map<String, Object> fareConditions;
    private Instant expiresAt;
    private Instant cancelledAt;
    private String statusReason;
    private LocalDateTime createdAt;
}
