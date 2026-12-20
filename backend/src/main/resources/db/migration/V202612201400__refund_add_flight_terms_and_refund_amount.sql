-- Cancellation of paid bookings (WBS-7.2). The fare rule of a flight is stored on its booking by the server,
-- so a refund never depends on what the browser says. The refund amount is stored on the payment: a flight
-- fare can keep a penalty, so what is given back may be less than what was paid.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS refund_allowed BOOLEAN;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS refund_penalty NUMERIC(12, 2);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS refund_amount NUMERIC(12, 2);

ALTER TABLE bookings ADD CONSTRAINT ck_bookings_refund_penalty CHECK (refund_penalty IS NULL OR refund_penalty >= 0);
ALTER TABLE payments ADD CONSTRAINT ck_payments_refund_amount
    CHECK (refund_amount IS NULL OR (refund_amount > 0 AND refund_amount <= amount));
