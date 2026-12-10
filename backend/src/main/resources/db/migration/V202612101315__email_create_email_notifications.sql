-- Email notifications (FR-54, ER v1.3 decision 21, Figure 2): one row per email the system tries to send.
-- Emails are sent synchronously, so a row is written once as SENT (with sent_at) or FAILED (with error_message).
-- QUEUED stays allowed (glossary v1.1, FR-54) but is not used.
--
-- booking_id has no foreign key yet: the bookings table is not on main. The foreign key and its index are added by
-- V<timestamp>__email_add_bookings_fk.sql after Anil's bookings migration is merged.

CREATE TABLE email_notifications (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    booking_id    BIGINT,
    type          VARCHAR(30)  NOT NULL,
    recipient     VARCHAR(255) NOT NULL,
    status        VARCHAR(10)  NOT NULL,
    sent_at       TIMESTAMPTZ,
    error_message TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_email_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_email_notifications_type CHECK (type IN (
        'REGISTRATION', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PAYMENT_RECEIPT', 'CANCELLATION', 'REFUND')),
    CONSTRAINT ck_email_notifications_status CHECK (status IN ('QUEUED', 'SENT', 'FAILED'))
);

CREATE INDEX idx_email_notifications_user_id ON email_notifications (user_id);
