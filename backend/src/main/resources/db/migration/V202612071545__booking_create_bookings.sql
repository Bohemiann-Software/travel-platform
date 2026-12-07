-- Bookings (WBS-6.1). One booking holds exactly one item (FLIGHT | HOTEL | PACKAGE).
-- Named after the team rule V<yyyyMMddHHmm>__<module>_<description> (ER v1.3).
-- hotel_id and package_id have no foreign key yet: the packages table does not
-- exist, and the hotels one is added together with it in a later change.

CREATE TABLE IF NOT EXISTS bookings (
    id BIGSERIAL PRIMARY KEY,
    booking_number VARCHAR(20) NOT NULL,
    user_id BIGINT NOT NULL,
    item_type VARCHAR(20) NOT NULL,
    hotel_id BIGINT,
    package_id BIGINT,
    external_offer_id VARCHAR(255),
    status VARCHAR(20) NOT NULL,
    traveler_count SMALLINT NOT NULL,
    service_start_date DATE NOT NULL,
    service_end_date DATE NOT NULL,
    total_amount NUMERIC(12, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    snapshot_details JSONB,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_bookings_booking_number UNIQUE (booking_number),
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_bookings_status
        CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_bookings_item_type CHECK (item_type IN ('FLIGHT', 'HOTEL', 'PACKAGE')),
    -- ER v1.3 also requires hotel_id for HOTEL. Not enforced yet: the booking code accepts a hotel
    -- booking by external offer id only, because it does not store the hotel locally yet.
    CONSTRAINT ck_bookings_item_target CHECK (
        (item_type <> 'FLIGHT' OR (hotel_id IS NULL AND package_id IS NULL))
        AND (item_type <> 'HOTEL' OR package_id IS NULL)
        AND (item_type <> 'PACKAGE' OR (package_id IS NOT NULL AND hotel_id IS NULL))
    ),
    CONSTRAINT ck_bookings_traveler_count CHECK (traveler_count >= 1),
    CONSTRAINT ck_bookings_service_dates CHECK (service_end_date >= service_start_date)
);

CREATE INDEX IF NOT EXISTS idx_bookings_user_id ON bookings (user_id);
CREATE INDEX IF NOT EXISTS idx_bookings_hotel_id ON bookings (hotel_id);
CREATE INDEX IF NOT EXISTS idx_bookings_package_id ON bookings (package_id);
CREATE INDEX IF NOT EXISTS idx_bookings_status ON bookings (status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_expires_at ON bookings (status, expires_at);
CREATE INDEX IF NOT EXISTS idx_bookings_status_service_end_date ON bookings (status, service_end_date);
