-- A flight and a stay can be paid on one checkout page: one payments row per booking, both rows with the
-- same checkout token and the same gateway payment id, so neither is unique any more.
ALTER TABLE payments DROP CONSTRAINT IF EXISTS uq_payments_token;
ALTER TABLE payments DROP CONSTRAINT IF EXISTS uq_payments_gateway_payment_id;

CREATE INDEX IF NOT EXISTS idx_payments_token ON payments (token);
