-- A traveller can remove a finished (completed, cancelled or expired) booking from My bookings.
-- The row stays for the records, payments and reviews; it is only hidden from that traveller's list.
ALTER TABLE bookings ADD COLUMN deleted_by_user_at TIMESTAMPTZ;
