CREATE TABLE package_flights (
    package_id BIGINT NOT NULL,
    flight_order INTEGER NOT NULL,
    flight_id BIGINT,
    origin VARCHAR(120),
    destination VARCHAR(120),
    airline VARCHAR(120),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (package_id, flight_order),
    CONSTRAINT fk_package_flights_package FOREIGN KEY (package_id)
        REFERENCES packages (id) ON DELETE CASCADE,
    CONSTRAINT ck_package_flights_order CHECK (flight_order >= 0),
    CONSTRAINT ck_package_flights_id CHECK (flight_id IS NULL OR flight_id > 0)
);

INSERT INTO package_flights (package_id, flight_order, origin, destination, airline)
SELECT id, 0, NULLIF(BTRIM(flight_origin), ''), NULLIF(BTRIM(flight_destination), ''),
       NULLIF(BTRIM(airline), '')
FROM packages
WHERE NULLIF(BTRIM(flight_origin), '') IS NOT NULL
   OR NULLIF(BTRIM(flight_destination), '') IS NOT NULL
   OR NULLIF(BTRIM(airline), '') IS NOT NULL;
