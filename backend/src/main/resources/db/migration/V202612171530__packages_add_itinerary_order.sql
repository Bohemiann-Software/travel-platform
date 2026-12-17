ALTER TABLE package_flights
    ADD COLUMN display_order INTEGER;

ALTER TABLE package_hotels
    ADD COLUMN display_order INTEGER;

ALTER TABLE package_activities
    ADD COLUMN display_order INTEGER;

UPDATE package_flights
SET display_order = flight_order;

UPDATE package_hotels hotel
SET display_order =
        (SELECT COUNT(*) FROM package_flights flight
         WHERE flight.package_id = hotel.package_id)
        + (SELECT COUNT(*) FROM package_hotels earlier
           WHERE earlier.package_id = hotel.package_id
             AND earlier.hotel_id < hotel.hotel_id);

UPDATE package_activities activity
SET display_order =
        (SELECT COUNT(*) FROM package_flights flight
         WHERE flight.package_id = activity.package_id)
        + (SELECT COUNT(*) FROM package_hotels hotel
           WHERE hotel.package_id = activity.package_id)
        + (SELECT COUNT(*) FROM package_activities earlier
           WHERE earlier.package_id = activity.package_id
             AND (earlier.day_number < activity.day_number
                  OR (earlier.day_number = activity.day_number
                      AND earlier.activity_id < activity.activity_id)));

ALTER TABLE package_flights
    ALTER COLUMN display_order SET NOT NULL;

ALTER TABLE package_hotels
    ALTER COLUMN display_order SET NOT NULL;

ALTER TABLE package_activities
    ALTER COLUMN display_order SET NOT NULL;

ALTER TABLE package_flights
    ADD CONSTRAINT ck_package_flights_display_order CHECK (display_order >= 0);

ALTER TABLE package_hotels
    ADD CONSTRAINT ck_package_hotels_display_order CHECK (display_order >= 0);

ALTER TABLE package_activities
    ADD CONSTRAINT ck_package_activities_display_order CHECK (display_order >= 0);
