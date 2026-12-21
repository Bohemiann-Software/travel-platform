-- Cancellation of paid bookings (WBS-7.2). The refund amount is stored on the payment: a flight fare can keep
-- a penalty, so what is given back may be less than what was paid. The fare rule itself is read from
-- bookings.fare_conditions.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS refund_amount NUMERIC(12, 2);

ALTER TABLE payments ADD CONSTRAINT ck_payments_refund_amount
    CHECK (refund_amount IS NULL OR (refund_amount > 0 AND refund_amount <= amount));
