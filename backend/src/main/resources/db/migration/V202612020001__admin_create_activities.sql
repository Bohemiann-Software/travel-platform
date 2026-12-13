CREATE TABLE activities (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR NOT NULL,
    city VARCHAR NOT NULL,
    description TEXT,
    duration_minutes INTEGER NOT NULL,
    price NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_activities_name CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT ck_activities_city CHECK (city ~ '[^[:space:]]'),
    CONSTRAINT ck_activities_duration CHECK (duration_minutes >= 15),
    CONSTRAINT ck_activities_price CHECK (price >= 0 AND price <> 'NaN'::numeric),
    CONSTRAINT ck_activities_currency CHECK (currency COLLATE "C" ~ '^[A-Z]{3}$')
);
