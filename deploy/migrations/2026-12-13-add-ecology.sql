-- One-off: add the ecology log to a database db-init built before it (2026-12-13, ecology log).
-- Runbook: docs/runbooks/local-stack.md, "Adding the ecology log (one-off)".
--
-- It creates the tables sighting, sighting_participant, sighting_interaction, sighting_candidate, sighting_photo,
-- watch, watch_found, story, story_sighting and story_watch, empty, with their indexes, exactly as
-- domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql defines them (without its DROPs), so
-- db-init's drift check passes afterwards. db-init loads no ecology records (as it loads no garden or soil records),
-- so neither does this.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when any of the tables already exists. It is one DO block, so it is one
-- statement and one transaction: it either adds everything or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that composes the ecology log.

DO $ecology$
DECLARE
    existing TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('sighting') IS NOT NULL THEN existing := existing || 'sighting'::TEXT; END IF;
    IF to_regclass('sighting_participant') IS NOT NULL THEN existing := existing || 'sighting_participant'::TEXT; END IF;
    IF to_regclass('sighting_interaction') IS NOT NULL THEN existing := existing || 'sighting_interaction'::TEXT; END IF;
    IF to_regclass('sighting_candidate') IS NOT NULL THEN existing := existing || 'sighting_candidate'::TEXT; END IF;
    IF to_regclass('sighting_photo') IS NOT NULL THEN existing := existing || 'sighting_photo'::TEXT; END IF;
    IF to_regclass('watch') IS NOT NULL THEN existing := existing || 'watch'::TEXT; END IF;
    IF to_regclass('watch_found') IS NOT NULL THEN existing := existing || 'watch_found'::TEXT; END IF;
    IF to_regclass('story') IS NOT NULL THEN existing := existing || 'story'::TEXT; END IF;
    IF to_regclass('story_sighting') IS NOT NULL THEN existing := existing || 'story_sighting'::TEXT; END IF;
    IF to_regclass('story_watch') IS NOT NULL THEN existing := existing || 'story_watch'::TEXT; END IF;
    IF cardinality(existing) > 0 THEN
        RAISE EXCEPTION 'Refusing to add the ecology log: % already exist(s). Nothing was changed.',
            array_to_string(existing, ', ');
    END IF;

    CREATE TABLE sighting (
        id                        UUID PRIMARY KEY,
        observed_by               VARCHAR(128)     NOT NULL,        -- naturalist slug, no FK
        observed_on               TIMESTAMPTZ      NOT NULL,
        zone_name                 VARCHAR(64),                      -- soft ref to zone_info.name, no FK
        sub_zone_name             VARCHAR(64),                      -- soft ref to sub_zone.name, no FK
        area_lat                  INTEGER,                          -- GridCell latIndex, null together with area_lon
        area_lon                  INTEGER,
        notes                     TEXT,
        identification_confidence DOUBLE PRECISION,                 -- null group: absent when no Identification
        identification_evidence   TEXT,
        CONSTRAINT sighting_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
        CONSTRAINT sighting_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_name IS NOT NULL)
    );
    CREATE INDEX sighting_observed_by_idx ON sighting (observed_by, observed_on DESC);

    CREATE TABLE sighting_participant (
        sighting_id    UUID         NOT NULL REFERENCES sighting (id) ON DELETE CASCADE,
        ordinal        INTEGER      NOT NULL,
        subject_domain VARCHAR(64)  NOT NULL,
        subject_rank   VARCHAR(32)  NOT NULL,
        subject_name   VARCHAR(128) NOT NULL,
        count          INTEGER,
        stage          VARCHAR(40),
        PRIMARY KEY (sighting_id, ordinal)
    );
    CREATE INDEX sighting_participant_subject_idx ON sighting_participant (subject_domain, subject_rank, subject_name);

    CREATE TABLE sighting_interaction (
        sighting_id    UUID         NOT NULL REFERENCES sighting (id) ON DELETE CASCADE,
        ordinal        INTEGER      NOT NULL,
        subject_domain VARCHAR(64)  NOT NULL,
        subject_rank   VARCHAR(32)  NOT NULL,
        subject_name   VARCHAR(128) NOT NULL,
        kind           VARCHAR(32)  NOT NULL,
        object_domain  VARCHAR(64)  NOT NULL,
        object_rank    VARCHAR(32)  NOT NULL,
        object_name    VARCHAR(128) NOT NULL,
        PRIMARY KEY (sighting_id, ordinal)
    );

    CREATE TABLE sighting_candidate (
        sighting_id     UUID             NOT NULL REFERENCES sighting (id) ON DELETE CASCADE,
        ordinal         INTEGER          NOT NULL,
        scientific_name TEXT             NOT NULL,
        common_name     TEXT,
        confidence      DOUBLE PRECISION,                           -- nullable: an unscored runner-up
        PRIMARY KEY (sighting_id, ordinal)
    );

    CREATE TABLE sighting_photo (
        id            UUID PRIMARY KEY,
        sighting_id   UUID         NOT NULL REFERENCES sighting (id),   -- no cascade: the photo goes first
        date_added    TIMESTAMPTZ  NOT NULL,
        resource_name VARCHAR(255) NOT NULL
    );
    CREATE INDEX sighting_photo_sighting_idx ON sighting_photo (sighting_id);

    CREATE TABLE watch (
        id               UUID PRIMARY KEY,
        observed_by      VARCHAR(128) NOT NULL,                     -- naturalist slug, no FK
        target_domain    VARCHAR(64)  NOT NULL,
        target_rank      VARCHAR(32)  NOT NULL,
        target_name      VARCHAR(128) NOT NULL,
        target_count     INTEGER,
        target_stage     VARCHAR(40),
        started_on       TIMESTAMPTZ  NOT NULL,
        duration_seconds BIGINT       NOT NULL,
        zone_name        VARCHAR(64),
        sub_zone_name    VARCHAR(64),
        area_lat         INTEGER,
        area_lon         INTEGER,
        notes            TEXT,
        CONSTRAINT watch_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
        CONSTRAINT watch_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_name IS NOT NULL)
    );
    CREATE INDEX watch_observed_by_idx ON watch (observed_by, started_on DESC);
    CREATE INDEX watch_target_idx ON watch (target_domain, target_rank, target_name);

    CREATE TABLE watch_found (
        watch_id       UUID         NOT NULL REFERENCES watch (id) ON DELETE CASCADE,
        ordinal        INTEGER      NOT NULL,
        subject_domain VARCHAR(64)  NOT NULL,
        subject_rank   VARCHAR(32)  NOT NULL,
        subject_name   VARCHAR(128) NOT NULL,
        kind           VARCHAR(32)  NOT NULL,
        count          INTEGER      NOT NULL,
        PRIMARY KEY (watch_id, ordinal)
    );
    CREATE INDEX watch_found_subject_idx ON watch_found (subject_domain, subject_rank, subject_name);

    CREATE TABLE story (
        id         UUID PRIMARY KEY,
        written_by VARCHAR(128) NOT NULL,                           -- naturalist slug, no FK
        title      VARCHAR(120) NOT NULL,
        body       TEXT         NOT NULL,
        written_on TIMESTAMPTZ  NOT NULL
    );
    CREATE INDEX story_written_by_idx ON story (written_by, written_on DESC);

    CREATE TABLE story_sighting (
        story_id    UUID    NOT NULL REFERENCES story (id) ON DELETE CASCADE,
        sighting_id UUID    NOT NULL REFERENCES sighting (id) ON DELETE CASCADE,
        ordinal     INTEGER NOT NULL,
        PRIMARY KEY (story_id, ordinal)
    );
    CREATE INDEX story_sighting_sighting_idx ON story_sighting (sighting_id);

    CREATE TABLE story_watch (
        story_id UUID    NOT NULL REFERENCES story (id) ON DELETE CASCADE,
        watch_id UUID    NOT NULL REFERENCES watch (id) ON DELETE CASCADE,
        ordinal  INTEGER NOT NULL,
        PRIMARY KEY (story_id, ordinal)
    );
    CREATE INDEX story_watch_watch_idx ON story_watch (watch_id);

    RAISE NOTICE 'added the ecology log tables';
END
$ecology$;
