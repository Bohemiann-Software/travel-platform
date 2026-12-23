-- The uploaded pictures. The backend has no persistent disk, so they are kept in the database.
CREATE TABLE uploaded_pictures (
    name VARCHAR(60) PRIMARY KEY,
    content_type VARCHAR(30) NOT NULL,
    data BYTEA NOT NULL,
    size_bytes INTEGER NOT NULL,
    owner_id BIGINT REFERENCES users (id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_uploaded_pictures_owner ON uploaded_pictures (owner_id);
