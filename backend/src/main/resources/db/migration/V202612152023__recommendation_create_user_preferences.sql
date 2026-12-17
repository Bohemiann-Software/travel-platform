-- User preferences for recommendations (FR-42, ER v1.3 decisions 18 and 19, Figure 2).
-- A user has at most one preference record; preferred cities and amenities are lists stored in their own tables.
-- Both budget_level and travel_style are optional: a user may save only some preferences.

CREATE TABLE user_preferences (
    user_id      BIGINT      PRIMARY KEY,
    budget_level SMALLINT,
    travel_style VARCHAR(20),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_user_preferences_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_preferences_budget_level CHECK (budget_level BETWEEN 1 AND 5),
    CONSTRAINT ck_user_preferences_travel_style
        CHECK (travel_style IN ('RELAX', 'CULTURE', 'ADVENTURE', 'BUSINESS', 'FAMILY'))
);

CREATE TABLE preferred_cities (
    user_id    BIGINT       NOT NULL,
    city       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_preferred_cities PRIMARY KEY (user_id, city),
    CONSTRAINT fk_preferred_cities_user_preferences
        FOREIGN KEY (user_id) REFERENCES user_preferences (user_id) ON DELETE CASCADE
);

CREATE TABLE preferred_amenities (
    user_id    BIGINT      NOT NULL,
    amenity_id BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_preferred_amenities PRIMARY KEY (user_id, amenity_id),
    CONSTRAINT fk_preferred_amenities_user_preferences
        FOREIGN KEY (user_id) REFERENCES user_preferences (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_preferred_amenities_amenity
        FOREIGN KEY (amenity_id) REFERENCES amenities (id) ON DELETE RESTRICT
);

-- user_id is already the first column of each primary key, so only amenity_id needs its own index.
CREATE INDEX idx_preferred_amenities_amenity_id ON preferred_amenities (amenity_id);
