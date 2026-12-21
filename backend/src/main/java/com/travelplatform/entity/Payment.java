package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One payment attempt for a booking. A new attempt for the same booking is a new row (glossary 4.2).
 * The card is never stored: the traveler pays on the gateway's hosted page.
 * {@code token} is the gateway's checkout token; {@code paymentTransactionId} is the gateway's id of the
 * paid item, needed for refunds.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "gateway", length = 30, nullable = false)
    private String gateway;

    @Column(name = "gateway_payment_id", unique = true)
    private String gatewayPaymentId;

    @Column(name = "token", nullable = false, unique = true)
    private String token;

    @Column(name = "payment_transaction_id")
    private String paymentTransactionId;

    @Column(name = "fraud_status", length = 20)
    private String fraudStatus;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private PaymentStatus status;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** What is given back: the amount minus any cancellation penalty. Set when the refund is claimed. */
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "gateway_refund_id")
    private String gatewayRefundId;

    @Column(name = "refunded_at")
    private Instant refundedAt;
}
