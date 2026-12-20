-- What is needed to book a planned flight or stay later (offer, dates, price), kept as JSON.
ALTER TABLE itinerary_items ADD COLUMN booking_draft TEXT;
