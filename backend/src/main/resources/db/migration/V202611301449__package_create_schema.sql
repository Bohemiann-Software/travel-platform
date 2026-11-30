CREATE TABLE IF NOT EXISTS hotels (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source VARCHAR(40) NOT NULL,
    external_id VARCHAR(120) NOT NULL,
    name VARCHAR(180) NOT NULL,
    city VARCHAR(120) NOT NULL,
    country VARCHAR(120) NOT NULL,
    stars SMALLINT,
    price_level SMALLINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_hotels_source_external_id UNIQUE (source, external_id),
    CONSTRAINT ck_hotels_stars CHECK (stars IS NULL OR stars BETWEEN 1 AND 5),
    CONSTRAINT ck_hotels_price_level CHECK (price_level IS NULL OR price_level BETWEEN 1 AND 5)
);

CREATE TABLE IF NOT EXISTS activities (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    city VARCHAR(120) NOT NULL,
    description TEXT,
    duration_minutes INTEGER NOT NULL,
    price NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE packages (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title VARCHAR(160) NOT NULL,
    destination VARCHAR(120) NOT NULL,
    description TEXT,
    duration_days SMALLINT NOT NULL,
    price_per_person NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL,
    flight_origin VARCHAR(120),
    flight_destination VARCHAR(120),
    airline VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_packages_duration CHECK (duration_days > 0),
    CONSTRAINT ck_packages_price CHECK (price_per_person > 0),
    CONSTRAINT ck_packages_currency CHECK (currency ~ '^[A-Z]{3}$')
);

CREATE INDEX ix_packages_active_destination ON packages (active, destination);

CREATE TABLE package_hotels (
    package_id BIGINT NOT NULL,
    hotel_id BIGINT NOT NULL,
    nights SMALLINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (package_id, hotel_id),
    CONSTRAINT fk_package_hotels_package FOREIGN KEY (package_id)
        REFERENCES packages (id) ON DELETE CASCADE,
    CONSTRAINT fk_package_hotels_hotel FOREIGN KEY (hotel_id)
        REFERENCES hotels (id),
    CONSTRAINT ck_package_hotels_nights CHECK (nights > 0)
);

CREATE TABLE package_activities (
    package_id BIGINT NOT NULL,
    activity_id BIGINT NOT NULL,
    day_number SMALLINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (package_id, activity_id),
    CONSTRAINT fk_package_activities_package FOREIGN KEY (package_id)
        REFERENCES packages (id) ON DELETE CASCADE,
    CONSTRAINT fk_package_activities_activity FOREIGN KEY (activity_id)
        REFERENCES activities (id),
    CONSTRAINT ck_package_activities_day CHECK (day_number > 0)
);

CREATE INDEX ix_package_hotels_hotel_id ON package_hotels (hotel_id);
CREATE INDEX ix_package_activities_activity_id ON package_activities (activity_id);
