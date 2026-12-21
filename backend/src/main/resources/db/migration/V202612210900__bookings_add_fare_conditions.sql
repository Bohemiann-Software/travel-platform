-- What the fare of a flight allows (refund, change, bags) at the time of booking, as the provider told us.
-- Kept on the booking so a later refund or change does not depend on an offer that has expired.
ALTER TABLE bookings ADD COLUMN fare_conditions JSONB;
