-- One-off: give zones an owner and a sharing level, in a database built with zone ids (2026-12-14-zone-ids.sql).
--
-- Run it with the owner's naturalist name: psql -v ON_ERROR_STOP=1 -v owner=<naturalist name> -f - < this file.
-- zone_info's title column is renamed name, the word the domain uses for it. zone_info gains owner_name (VARCHAR(64) NOT
-- NULL) and sharing (VARCHAR(16) NOT NULL), and a name becomes unique per owner whatever its case. Every existing zone is
-- given to the named naturalist and shared with EVERYONE. zone_share is created for the per-naturalist sharing, and
-- zone_photo for the dated gallery. The result matches
-- domains/zone/zone-repository-rdbms/src/main/resources/schema/zone.sql (without its DROPs), so db-init's drift check
-- passes afterwards. It is one DO block, so one transaction, and it refuses, changing nothing, when the owner is empty or
-- names no naturalist, or when zone_info.owner_name already exists (a second run).
-- It is not applied automatically; run it by hand against the hosted database before deploying the build that reads it.

-- psql does not substitute a variable inside a DO body, so the owner is handed over as a setting.
SELECT set_config('naturalist.zone_owner', :'owner', false);

DO $owner$
DECLARE
    zone_owner TEXT := current_setting('naturalist.zone_owner', true);
    zones      BIGINT;
BEGIN
    IF zone_owner IS NULL OR zone_owner = '' THEN
        RAISE EXCEPTION 'Refusing to give zones an owner: pass the owner with -v owner=<naturalist name>';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM naturalist WHERE name = zone_owner) THEN
        RAISE EXCEPTION 'Refusing to give zones an owner: ''%'' is not a naturalist', zone_owner;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'zone_info' AND column_name = 'owner_name') THEN
        RAISE EXCEPTION 'Refusing to give zones an owner: zone_info.owner_name already exists';
    END IF;

    ALTER TABLE zone_info RENAME COLUMN title TO name;
    -- A renamed column keeps its not-null constraint's old name; the drift check compares names. Postgres 18 names
    -- not-null constraints, so there is one to rename; Postgres 16 does not, so there is none.
    IF EXISTS (SELECT 1 FROM pg_constraint
               WHERE conrelid = 'zone_info'::regclass AND conname = 'zone_info_title_not_null') THEN
        ALTER TABLE zone_info RENAME CONSTRAINT zone_info_title_not_null TO zone_info_name_not_null;
    END IF;

    ALTER TABLE zone_info
        ADD COLUMN owner_name VARCHAR(64),
        ADD COLUMN sharing VARCHAR(16);
    UPDATE zone_info SET owner_name = zone_owner, sharing = 'EVERYONE';
    GET DIAGNOSTICS zones = ROW_COUNT;
    ALTER TABLE zone_info
        ALTER COLUMN owner_name SET NOT NULL,
        ALTER COLUMN sharing SET NOT NULL;

    CREATE UNIQUE INDEX zone_info_owner_name_key ON zone_info (owner_name, lower(name));

    CREATE TABLE zone_share (
        zone_id         BIGINT      NOT NULL REFERENCES zone_info (id),
        naturalist_name VARCHAR(64) NOT NULL,
        UNIQUE (zone_id, naturalist_name)
    );

    CREATE TABLE zone_photo (
        id            UUID         PRIMARY KEY,
        zone_id       BIGINT       NOT NULL REFERENCES zone_info (id),
        taken_on      DATE         NOT NULL,
        date_added    TIMESTAMPTZ  NOT NULL,
        resource_name VARCHAR(255) NOT NULL
    );

    CREATE INDEX zone_photo_zone_idx ON zone_photo (zone_id);

    RAISE NOTICE 'gave % zones an owner', zones;
END
$owner$;
