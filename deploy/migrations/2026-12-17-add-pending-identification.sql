-- One-off: add the table that holds a naturalist's identification requests (2026-12-17, asynchronous identification).
-- A photo is submitted, a row is stored here as WAITING, and a background worker settles it later: the row is then
-- deleted (the answer was kept and the sighting recorded), or becomes NOT_KEPT with the model's answer, or FAILED with
-- its reason. It creates pending_identification and its two indexes exactly as
-- domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql defines them (without its DROPs), so
-- db-init's drift check passes afterwards. There are no requests yet, so no rows are carried over, and it adds no key to
-- any other table (the naturalist, zone, sub-zone and sighting it names are soft references).
--
-- Refuses, and changes nothing, when pending_identification already exists, so it never runs over a table of
-- requests; it touches no other object. It is not applied automatically; run it by hand against the hosted database
-- before deploying the build that submits identifications.

DO $pending$
BEGIN
    IF to_regclass('pending_identification') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the pending identifications: pending_identification already exists. Nothing was changed.';
    END IF;

    CREATE TABLE pending_identification (
        id                UUID PRIMARY KEY,
        naturalist        VARCHAR(128) NOT NULL,                -- naturalist slug, no FK
        searched          JSONB        NOT NULL,                -- the form's participants, an array
        interactions      JSONB        NOT NULL,                -- the form's interactions, an array
        observed_on       TIMESTAMPTZ  NOT NULL,
        zone_id           UUID,                                 -- soft ref to zone_info.zone_id, no FK
        sub_zone_name     VARCHAR(64),                          -- soft ref to sub_zone.name, no FK
        area_lat          INTEGER,                              -- GridCell latIndex, null together with area_lon
        area_lon          INTEGER,
        notes             TEXT,
        target            TEXT         NOT NULL,
        count             INTEGER,
        stage             VARCHAR(40),
        location          TEXT,
        correcting        UUID,                                 -- soft ref to sighting.id, no FK
        photo             VARCHAR(255),                         -- the stored photo's file name, null once deleted
        status            VARCHAR(16)  NOT NULL,                -- WAITING, NOT_KEPT or FAILED
        submitted_at      TIMESTAMPTZ  NOT NULL,
        attempted_at      TIMESTAMPTZ,                          -- the worker's claim, null until one has claimed it
        answer            JSONB,                                -- present exactly when NOT_KEPT
        failure_reason    VARCHAR(32),                          -- the failure group is present exactly when FAILED
        failure_limit     TEXT,
        failure_reset_at  TIMESTAMPTZ,
        CONSTRAINT pending_identification_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
        CONSTRAINT pending_identification_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL),
        CONSTRAINT pending_identification_status CHECK (status IN ('WAITING', 'NOT_KEPT', 'FAILED')),
        CONSTRAINT pending_identification_answer_iff_not_kept CHECK ((answer IS NOT NULL) = (status = 'NOT_KEPT')),
        CONSTRAINT pending_identification_failure_iff_failed CHECK ((failure_reason IS NOT NULL) = (status = 'FAILED'))
    );
    CREATE INDEX pending_identification_naturalist_idx ON pending_identification (naturalist, submitted_at DESC);
    CREATE INDEX pending_identification_status_idx ON pending_identification (status, submitted_at);

    RAISE NOTICE 'pending_identification is in place';
END
$pending$;
