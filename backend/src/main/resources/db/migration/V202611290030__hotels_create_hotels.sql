-- Hotels, amenities and their join table (WBS-3.1).
-- Named after the team rule V<yyyyMMddHHmm>__<module>_<description> (ER v1.3, glossary v1.2).
--
-- A hotel row is written only when the hotel is first needed locally: on a
-- booking, a review or a package that uses it (ER v1.3, decision 2). Search
-- results are not persisted, so a search never writes to the database.
--
-- main_photo_url and thumbnail_url hold the provider's photo URLs; there is no
-- image table (UI design v1.0, section 6). price_level is filled by the hotels
-- module using the package rule of ER decision 20 applied to the nightly price.

CREATE TABLE IF NOT EXISTS hotels (
    id BIGSERIAL PRIMARY KEY,
    source VARCHAR(30) NOT NULL,
    external_id VARCHAR(100) NOT NULL,
    name VARCHAR(200) NOT NULL,
    city VARCHAR(100) NOT NULL,
    country VARCHAR(100) NOT NULL,
    address VARCHAR(300),
    stars SMALLINT,
    price_level SMALLINT,
    main_photo_url VARCHAR(500),
    thumbnail_url VARCHAR(500),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_hotels_source_external_id UNIQUE (source, external_id),
    CONSTRAINT ck_hotels_stars CHECK (stars IS NULL OR (stars BETWEEN 1 AND 5)),
    CONSTRAINT ck_hotels_price_level CHECK (price_level IS NULL OR (price_level BETWEEN 1 AND 5))
);

CREATE INDEX IF NOT EXISTS idx_hotels_city ON hotels (city);

CREATE TABLE IF NOT EXISTS amenities (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_amenities_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS hotel_amenities (
    hotel_id BIGINT NOT NULL,
    amenity_id BIGINT NOT NULL,
    CONSTRAINT pk_hotel_amenities PRIMARY KEY (hotel_id, amenity_id),
    CONSTRAINT fk_hotel_amenities_hotel FOREIGN KEY (hotel_id) REFERENCES hotels (id) ON DELETE CASCADE,
    CONSTRAINT fk_hotel_amenities_amenity FOREIGN KEY (amenity_id) REFERENCES amenities (id) ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_hotel_amenities_amenity_id ON hotel_amenities (amenity_id);

-- Seeded amenity reference list (glossary v1.2 section 4.6, ER v1.3).
INSERT INTO amenities (code, name) VALUES
    ('WIFI', 'Wi-Fi'),
    ('PARKING', 'Parking'),
    ('POOL', 'Swimming pool'),
    ('BREAKFAST', 'Breakfast included'),
    ('GYM', 'Fitness centre'),
    ('SPA', 'Spa'),
    ('RESTAURANT', 'Restaurant'),
    ('AIR_CONDITIONING', 'Air conditioning'),
    ('PET_FRIENDLY', 'Pets allowed'),
    ('AIRPORT_SHUTTLE', 'Airport shuttle')
ON CONFLICT (code) DO NOTHING;
