-- Real provider offer ids are several hundred characters long, so VARCHAR(255) rejected them.
ALTER TABLE bookings ALTER COLUMN external_offer_id TYPE TEXT;
