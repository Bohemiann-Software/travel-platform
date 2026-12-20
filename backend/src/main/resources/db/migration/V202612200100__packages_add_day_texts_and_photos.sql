-- What the admin writes about a package: a text for each day, and for each stay or activity a description and
-- photo addresses (one on each line). All of it is optional.
ALTER TABLE package_hotels
    ADD COLUMN description TEXT,
    ADD COLUMN photo_urls TEXT;

ALTER TABLE package_activities
    ADD COLUMN description TEXT,
    ADD COLUMN photo_urls TEXT;

CREATE TABLE package_days (
    package_id BIGINT NOT NULL REFERENCES packages (id) ON DELETE CASCADE,
    day_number SMALLINT NOT NULL,
    title VARCHAR(160),
    body TEXT,
    CONSTRAINT uk_package_days_package_day UNIQUE (package_id, day_number)
);
