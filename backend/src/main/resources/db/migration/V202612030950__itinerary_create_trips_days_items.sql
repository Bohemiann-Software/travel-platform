CREATE TABLE trips (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    destination VARCHAR(255) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_trips_user FOREIGN KEY (user_id)
        REFERENCES users (id),
    CONSTRAINT ck_trips_date_range CHECK (end_date >= start_date)
);

CREATE INDEX ix_trips_user_id ON trips (user_id);

CREATE TABLE trip_days (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trip_id BIGINT NOT NULL,
    day_number SMALLINT NOT NULL,
    day_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_trip_days_trip FOREIGN KEY (trip_id)
        REFERENCES trips (id) ON DELETE CASCADE,
    CONSTRAINT uk_trip_days_trip_number UNIQUE (trip_id, day_number),
    CONSTRAINT ck_trip_days_day_number CHECK (day_number > 0)
);

CREATE TABLE itinerary_items (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trip_day_id BIGINT NOT NULL,
    item_type VARCHAR(16) NOT NULL DEFAULT 'ACTIVITY',
    booking_id BIGINT,
    hotel_id BIGINT,
    activity_id BIGINT,
    title VARCHAR(255),
    start_time TIME,
    notes TEXT,
    position SMALLINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_itinerary_items_trip_day FOREIGN KEY (trip_day_id)
        REFERENCES trip_days (id) ON DELETE CASCADE,
    CONSTRAINT fk_itinerary_items_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id),
    CONSTRAINT fk_itinerary_items_hotel FOREIGN KEY (hotel_id)
        REFERENCES hotels (id),
    CONSTRAINT fk_itinerary_items_activity FOREIGN KEY (activity_id)
        REFERENCES activities (id),
    CONSTRAINT ck_itinerary_items_type CHECK (item_type IN ('FLIGHT', 'HOTEL', 'ACTIVITY')),
    CONSTRAINT ck_itinerary_items_position CHECK (position >= 0),
    CONSTRAINT ck_itinerary_items_hotel_type CHECK (
        hotel_id IS NULL OR item_type = 'HOTEL'
    ),
    CONSTRAINT ck_itinerary_items_activity_type CHECK (
        activity_id IS NULL OR item_type = 'ACTIVITY'
    ),
    CONSTRAINT ck_itinerary_items_booking_type CHECK (
        booking_id IS NULL OR item_type IN ('FLIGHT', 'HOTEL')
    ),
    CONSTRAINT ck_itinerary_items_has_title_or_link CHECK (
        booking_id IS NOT NULL
        OR hotel_id IS NOT NULL
        OR activity_id IS NOT NULL
        OR NULLIF(BTRIM(title), '') IS NOT NULL
    )
);

CREATE INDEX ix_itinerary_items_trip_day_id ON itinerary_items (trip_day_id);
CREATE INDEX ix_itinerary_items_booking_id ON itinerary_items (booking_id);
CREATE INDEX ix_itinerary_items_hotel_id ON itinerary_items (hotel_id);
CREATE INDEX ix_itinerary_items_activity_id ON itinerary_items (activity_id);
