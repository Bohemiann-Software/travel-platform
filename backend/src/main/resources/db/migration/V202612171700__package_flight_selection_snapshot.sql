ALTER TABLE package_flights
    ADD COLUMN offer_source VARCHAR(30);

ALTER TABLE package_flights
    ADD COLUMN offer_id VARCHAR(255);

ALTER TABLE package_flights
    ADD COLUMN flight_number VARCHAR(255);

ALTER TABLE package_flights
    ADD COLUMN departure_at VARCHAR(40);

ALTER TABLE package_flights
    ADD COLUMN arrival_at VARCHAR(40);

ALTER TABLE package_flights
    ADD COLUMN duration_minutes INTEGER;

ALTER TABLE package_flights
    ADD COLUMN stops INTEGER;

ALTER TABLE package_flights
    ADD CONSTRAINT ck_package_flights_duration CHECK (duration_minutes IS NULL OR duration_minutes >= 0);

ALTER TABLE package_flights
    ADD CONSTRAINT ck_package_flights_stops CHECK (stops IS NULL OR stops >= 0);
