-- One-off: replace the watch tables with the stakeout tables in a database the ecology log migration built
-- (2026-12-14, watches become stakeouts). Runbook: docs/runbooks/local-stack.md, "Watches become stakeouts (one-off)".
--
-- A watch became a stakeout, an aggregate of its info and its finds, and each find became an entity with an id of its
-- own. It drops watch, watch_found and story_watch and creates stakeout, stakeout_find and story_stakeout, empty, with
-- their indexes, exactly as domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql defines them
-- (without its DROPs), so db-init's drift check passes afterwards. It carries no rows over: it runs only while the watch
-- tables are empty.
--
-- It refuses (RAISE EXCEPTION, nothing changed) unless watch, watch_found and story_watch all exist and are all empty,
-- so it never drops a recorded watch and cannot run twice. It is one DO block, so it is one statement and one
-- transaction: it either replaces everything or changes nothing, with or without psql's --single-transaction. It
-- touches no other table. It is not applied automatically; run it by hand against the hosted database before
-- deploying the build that composes stakeouts.

DO $stakeout$
DECLARE
    missing  TEXT[] := ARRAY[]::TEXT[];
    occupied TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('watch') IS NULL THEN missing := missing || 'watch'::TEXT; END IF;
    IF to_regclass('watch_found') IS NULL THEN missing := missing || 'watch_found'::TEXT; END IF;
    IF to_regclass('story_watch') IS NULL THEN missing := missing || 'story_watch'::TEXT; END IF;
    IF cardinality(missing) > 0 THEN
        RAISE EXCEPTION 'Refusing to replace the watch tables: % do(es) not exist. Nothing was changed.',
            array_to_string(missing, ', ');
    END IF;

    IF EXISTS (SELECT 1 FROM watch) THEN occupied := occupied || 'watch'::TEXT; END IF;
    IF EXISTS (SELECT 1 FROM watch_found) THEN occupied := occupied || 'watch_found'::TEXT; END IF;
    IF EXISTS (SELECT 1 FROM story_watch) THEN occupied := occupied || 'story_watch'::TEXT; END IF;
    IF cardinality(occupied) > 0 THEN
        RAISE EXCEPTION 'Refusing to replace the watch tables: % hold(s) rows. Nothing was changed.',
            array_to_string(occupied, ', ');
    END IF;

    DROP TABLE story_watch;
    DROP TABLE watch_found;
    DROP TABLE watch;

    CREATE TABLE stakeout (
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
        CONSTRAINT stakeout_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
        CONSTRAINT stakeout_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_name IS NOT NULL)
    );
    CREATE INDEX stakeout_observed_by_idx ON stakeout (observed_by, started_on DESC);
    CREATE INDEX stakeout_target_idx ON stakeout (target_domain, target_rank, target_name);

    CREATE TABLE stakeout_find (
        id             UUID PRIMARY KEY,
        stakeout_id    UUID         NOT NULL REFERENCES stakeout (id),   -- no cascade: the finds go first
        subject_domain VARCHAR(64)  NOT NULL,
        subject_rank   VARCHAR(32)  NOT NULL,
        subject_name   VARCHAR(128) NOT NULL,
        kind           VARCHAR(32)  NOT NULL,
        count          INTEGER      NOT NULL
    );
    CREATE INDEX stakeout_find_stakeout_idx ON stakeout_find (stakeout_id);
    CREATE INDEX stakeout_find_subject_idx ON stakeout_find (subject_domain, subject_rank, subject_name);

    CREATE TABLE story_stakeout (
        story_id    UUID    NOT NULL REFERENCES story (id) ON DELETE CASCADE,
        stakeout_id UUID    NOT NULL REFERENCES stakeout (id) ON DELETE CASCADE,
        ordinal     INTEGER NOT NULL,
        PRIMARY KEY (story_id, ordinal)
    );
    CREATE INDEX story_stakeout_stakeout_idx ON story_stakeout (stakeout_id);

    RAISE NOTICE 'replaced the watch tables with the stakeout tables';
END
$stakeout$;
