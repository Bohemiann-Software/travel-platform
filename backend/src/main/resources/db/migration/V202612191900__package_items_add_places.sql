-- Where a hotel or activity of a package is, and an optional time of day. Both are set per package, next to the
-- display order, and stay empty unless the admin fills them in: a stop without a place is not drawn on the map.
ALTER TABLE package_hotels
    ADD COLUMN latitude DOUBLE PRECISION,
    ADD COLUMN longitude DOUBLE PRECISION,
    ADD COLUMN start_time TIME;

ALTER TABLE package_activities
    ADD COLUMN latitude DOUBLE PRECISION,
    ADD COLUMN longitude DOUBLE PRECISION,
    ADD COLUMN start_time TIME;

ALTER TABLE package_hotels
    ADD CONSTRAINT ck_package_hotels_place CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180));

ALTER TABLE package_activities
    ADD CONSTRAINT ck_package_activities_place CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180));
