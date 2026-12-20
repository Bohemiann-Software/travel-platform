-- Why a booking expired: the payment time ran out, or the flight or the stay is no longer available.
ALTER TABLE bookings ADD COLUMN status_reason VARCHAR(30);
UPDATE bookings SET status_reason = 'PAYMENT_TIME_EXPIRED' WHERE status = 'EXPIRED';
