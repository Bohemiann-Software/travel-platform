-- Reviews and ratings (WBS-12.1). Frozen ER v1.3, table "reviews".
-- Named after the team rule V<yyyyMMddHHmm>__<module>_<description>.
--
-- A review is written for a COMPLETED booking and is about the hotel or the
-- package of that booking. The service layer checks that the booking is
-- COMPLETED and belongs to the author; the constraints below keep the data
-- honest even if a bug lets a bad row through:
--   * rating is a whole number 1..5
--   * exactly one of hotel_id, package_id is set
--   * one review per booking, and one per user and hotel / user and package
--     (a DELETED review keeps its row, so it still blocks a second review)
-- package_id has no foreign key yet: the packages table does not exist
-- (same reason as bookings.package_id). Add the key together with that table.
-- Reviews are never cascade-deleted (ON DELETE RESTRICT).

CREATE TABLE IF NOT EXISTS reviews (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    hotel_id BIGINT,
    package_id BIGINT,
    rating SMALLINT NOT NULL,
    comment TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    deleted_by BIGINT,
    deleted_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reviews_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_hotel FOREIGN KEY (hotel_id) REFERENCES hotels (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_deleted_by FOREIGN KEY (deleted_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_reviews_booking UNIQUE (booking_id),
    CONSTRAINT uq_reviews_user_hotel UNIQUE (user_id, hotel_id),
    CONSTRAINT uq_reviews_user_package UNIQUE (user_id, package_id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_status CHECK (status IN ('PUBLISHED', 'DELETED')),
    CONSTRAINT ck_reviews_comment_length CHECK (char_length(comment) BETWEEN 1 AND 2000),
    CONSTRAINT ck_reviews_target CHECK (
        (hotel_id IS NOT NULL AND package_id IS NULL)
        OR (hotel_id IS NULL AND package_id IS NOT NULL)
    ),
    CONSTRAINT ck_reviews_deleted CHECK (
        (status = 'PUBLISHED' AND deleted_by IS NULL AND deleted_at IS NULL)
        OR (status = 'DELETED' AND deleted_by IS NOT NULL AND deleted_at IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_reviews_user_id ON reviews (user_id);
CREATE INDEX IF NOT EXISTS idx_reviews_hotel_id_status ON reviews (hotel_id, status);
CREATE INDEX IF NOT EXISTS idx_reviews_package_id_status ON reviews (package_id, status);
CREATE INDEX IF NOT EXISTS idx_reviews_deleted_by ON reviews (deleted_by);
