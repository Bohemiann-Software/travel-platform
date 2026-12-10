-- From the repository root: pg_virtualenv -v 16 psql -X -f backend/src/test/sql/activities_schema_test.sql
\set ON_ERROR_STOP on
BEGIN;
CREATE SCHEMA activities_schema_test;
SET LOCAL search_path = activities_schema_test;
\ir ../../main/resources/db/migration/V202611290031__admin_create_activities.sql

DO $$
DECLARE
    free_activity activities%ROWTYPE;
    invalid RECORD;
BEGIN
    INSERT INTO activities (name, city, duration_minutes, price, currency)
    VALUES ('Walking tour', 'Istanbul', 15, 0, 'EUR')
    RETURNING * INTO free_activity;

    IF free_activity.id IS NULL OR free_activity.active IS DISTINCT FROM true
       OR free_activity.created_at IS NULL OR free_activity.updated_at IS NULL THEN
        RAISE EXCEPTION 'Missing identity, active flag or audit timestamp on insert';
    END IF;

    -- The same city may offer another activity with the same name.
    INSERT INTO activities (name, city, description, duration_minutes, price, currency)
    VALUES ('Walking tour', 'Istanbul', 'Evening route', 90, 12.50, 'EUR');

    UPDATE activities SET active = false WHERE id = free_activity.id;
    IF NOT EXISTS (SELECT 1 FROM activities WHERE id = free_activity.id AND active = false) THEN
        RAISE EXCEPTION 'Deactivating an activity must preserve the row';
    END IF;

    FOR invalid IN
        SELECT * FROM (VALUES
            ('missing name',     NULL,   'City', 15,   0,     'EUR'),
            ('blank name',       E'\t',  'City', 15,   0,     'EUR'),
            ('missing city',     'Tour', NULL,   15,   0,     'EUR'),
            ('blank city',       'Tour', '  ',   15,   0,     'EUR'),
            ('missing duration', 'Tour', 'City', NULL, 0,     'EUR'),
            ('too short',        'Tour', 'City', 14,   0,     'EUR'),
            ('missing price',    'Tour', 'City', 15,   NULL,  'EUR'),
            ('negative price',   'Tour', 'City', 15,   -0.01, 'EUR'),
            ('missing currency', 'Tour', 'City', 15,   0,     NULL),
            ('short currency',   'Tour', 'City', 15,   0,     'EU'),
            ('lowercase code',   'Tour', 'City', 15,   0,     'eur'),
            ('nonletter code',   'Tour', 'City', 15,   0,     'E1R')
        ) AS cases(label, name, city, minutes, price, currency)
    LOOP
        BEGIN
            INSERT INTO activities (name, city, duration_minutes, price, currency)
            VALUES (invalid.name, invalid.city, invalid.minutes, invalid.price, invalid.currency);
            RAISE EXCEPTION 'Expected database to reject case: %', invalid.label;
        EXCEPTION WHEN check_violation OR not_null_violation THEN
            NULL; -- The database rejected this input as required.
        END;
    END LOOP;
END;
$$;
ROLLBACK;
