package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * A traveler's booking of exactly one item (flight, hotel or package).
 * {@code hotelId} and {@code packageId} are plain columns without foreign keys for now:
 * the packages table does not exist yet and the booking code does not store hotels yet.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "bookings")
public class Booking extends BaseEntity {

    @Column(name = "booking_number", length = 20, nullable = false, unique = true)
    private String bookingNumber;

    /** Null after the account was deleted by an administrator; the booking is kept for the records. */
    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", length = 20, nullable = false)
    private BookingItemType itemType;

    @Column(name = "hotel_id")
    private Long hotelId;

    @Column(name = "package_id")
    private Long packageId;

    @Column(name = "starting_option_key", length = 36)
    private String startingOptionKey;

    // TEXT: provider offer ids run to hundreds of characters and have no documented limit.
    @Column(name = "external_offer_id", columnDefinition = "TEXT")
    private String externalOfferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private BookingStatus status;

    @Column(name = "traveler_count", nullable = false)
    private short travelerCount;

    @Column(name = "service_start_date", nullable = false)
    private LocalDate serviceStartDate;

    @Column(name = "service_end_date", nullable = false)
    private LocalDate serviceEndDate;

    @Column(name = "total_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal totalAmount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    /** Fare rule the provider gave for a flight: null when it did not say. Set by the server, never by the client. */
    @Column(name = "refund_allowed")
    private Boolean refundAllowed;

    /** What the fare keeps when a flight is cancelled, in the booking currency; null when not given. */
    @Column(name = "refund_penalty", precision = 12, scale = 2)
    private BigDecimal refundPenalty;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_details")
    private Map<String, Object> snapshotDetails;

    /** What the flight fare allows (refund, change, bags) when it was booked. Null for hotels, packages and unknown fares. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fare_conditions")
    private Map<String, Object> fareConditions;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Why a booking is EXPIRED: PAYMENT_TIME_EXPIRED, FLIGHT_UNAVAILABLE or HOTEL_UNAVAILABLE. Null otherwise. */
    @Column(name = "status_reason", length = 30)
    private String statusReason;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;
}
