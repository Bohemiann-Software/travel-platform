CREATE TABLE package_starting_options (
    package_id BIGINT NOT NULL,
    option_key VARCHAR(36) NOT NULL,
    departure_date DATE NOT NULL,
    capacity INTEGER NOT NULL,
    price_per_person NUMERIC(10,2) NOT NULL,
    offer_source VARCHAR(30) NOT NULL,
    offer_id VARCHAR(255) NOT NULL,
    origin VARCHAR(3) NOT NULL,
    destination VARCHAR(3) NOT NULL,
    airline VARCHAR(120),
    flight_number VARCHAR(255),
    departure_at VARCHAR(40) NOT NULL,
    arrival_at VARCHAR(40),
    duration_minutes INTEGER,
    stops INTEGER,
    PRIMARY KEY (package_id, option_key),
    CONSTRAINT fk_starting_options_package FOREIGN KEY (package_id) REFERENCES packages (id) ON DELETE CASCADE,
    CONSTRAINT ck_starting_options_capacity CHECK (capacity > 0),
    CONSTRAINT ck_starting_options_price CHECK (price_per_person > 0)
);

ALTER TABLE bookings ADD COLUMN starting_option_key VARCHAR(36);
CREATE INDEX ix_bookings_starting_option ON bookings (package_id, starting_option_key, service_start_date);
