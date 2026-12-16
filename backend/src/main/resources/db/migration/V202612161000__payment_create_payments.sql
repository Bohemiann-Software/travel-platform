-- Payments (WBS-7.2). One row per payment attempt: a new attempt for the same booking is a new row
-- (glossary 4.2), so booking_id is not unique. The card is never stored: the traveler pays on the
-- gateway's hosted page. Named after the team rule V<yyyyMMddHHmm>__<module>_<description> (ER v1.3).

CREATE TABLE IF NOT EXISTS payments (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    gateway VARCHAR(30) NOT NULL,
    gateway_payment_id VARCHAR(255),
    token VARCHAR(255) NOT NULL,
    payment_transaction_id VARCHAR(255),
    fraud_status VARCHAR(20),
    amount NUMERIC(12, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL,
    paid_at TIMESTAMP WITH TIME ZONE,
    gateway_refund_id VARCHAR(255),
    refunded_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_payments_token UNIQUE (token),
    CONSTRAINT uq_payments_gateway_payment_id UNIQUE (gateway_payment_id),
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE RESTRICT,
    CONSTRAINT ck_payments_status
        CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUND_PENDING', 'REFUNDED', 'REFUND_FAILED')),
    CONSTRAINT ck_payments_amount CHECK (amount > 0)
);

CREATE INDEX IF NOT EXISTS idx_payments_booking_id ON payments (booking_id);
