CREATE TABLE package_departures (
    package_id BIGINT NOT NULL,
    departure_date DATE NOT NULL,
    capacity INTEGER NOT NULL,
    PRIMARY KEY (package_id, departure_date),
    CONSTRAINT fk_package_departures_package FOREIGN KEY (package_id)
        REFERENCES packages (id) ON DELETE CASCADE,
    CONSTRAINT ck_package_departures_capacity CHECK (capacity > 0)
);

CREATE INDEX ix_package_departures_departure_date ON package_departures (departure_date);
