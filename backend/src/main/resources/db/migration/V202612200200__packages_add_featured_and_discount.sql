-- The admin chooses which packages are on the opening page and may mark one with a discount percentage.
ALTER TABLE packages
    ADD COLUMN featured BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN discount_percent SMALLINT;

ALTER TABLE packages
    ADD CONSTRAINT ck_packages_discount_percent CHECK (discount_percent IS NULL OR discount_percent BETWEEN 1 AND 90);
