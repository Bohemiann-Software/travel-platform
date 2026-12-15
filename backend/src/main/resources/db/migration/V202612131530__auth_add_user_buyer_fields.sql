-- Add buyer/billing fields required by iyzico Checkout Form to user profiles.
-- Kept nullable so registration remains minimal (FR-01) and partial profile saves work.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS identity_number VARCHAR(32),
    ADD COLUMN IF NOT EXISTS address VARCHAR(255),
    ADD COLUMN IF NOT EXISTS city VARCHAR(100),
    ADD COLUMN IF NOT EXISTS country VARCHAR(100);
