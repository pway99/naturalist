-- One-off: give the vertebrates their sightings and photos, in a database that has the vertebrates without them
-- (2026-12-29). Runbook: docs/runbooks/local-stack.md, "Adding the vertebrates' photos (one-off)".
--
-- It creates vertebrate_observation, vertebrate_observation_candidate and vertebrate_image as
-- domains/vertebrates/vertebrates-repository-rdbms/src/main/resources/schema/vertebrates.sql defines them. They start
-- empty: photos arrive when a naturalist shares one from the journal.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when one of the tables already exists, or when the vertebrates are
-- missing: run 2026-12-29-add-vertebrates.sql first. It is one DO block, so it either adds everything or changes nothing.
-- It is not applied automatically; run it by hand before starting a build that shares vertebrate photos. Tested by
-- AddVertebratesMigrationIT.

DO $photos$
BEGIN
    IF to_regclass('vertebrate_order') IS NULL THEN
        RAISE EXCEPTION 'Refusing to add the vertebrate photos: run 2026-12-29-add-vertebrates.sql first. Nothing was changed.';
    END IF;
    IF to_regclass('vertebrate_observation') IS NOT NULL OR to_regclass('vertebrate_image') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the vertebrate photos: their tables already exist. Nothing was changed.';
    END IF;

    CREATE TABLE vertebrate_observation (
        id                       UUID PRIMARY KEY,
        observed_by              VARCHAR(128) NOT NULL,            -- naturalist slug, no FK
        subject_rank             VARCHAR(16)  NOT NULL,            -- ORDER|FAMILY|GENUS|SPECIES
        subject                  VARCHAR(64)  NOT NULL,            -- polymorphic rank ref, no FK
        observed_on              TIMESTAMPTZ  NOT NULL,
        notes                    TEXT,
        location                 TEXT,
        area_lat                 INTEGER,                          -- GridCell latIndex, null together with area_lon
        area_lon                 INTEGER,                          -- GridCell lonIndex
        identification_confidence DOUBLE PRECISION,               -- null group: absent when no Identification
        identification_evidence  TEXT,
        CONSTRAINT vertebrate_observation_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL))
    );
    CREATE TABLE vertebrate_observation_candidate (
        observation_id  UUID             NOT NULL REFERENCES vertebrate_observation(id),
        ordinal         INTEGER          NOT NULL,
        scientific_name TEXT             NOT NULL,
        common_name     TEXT,
        confidence      DOUBLE PRECISION,                   -- nullable: an unscored runner-up
        PRIMARY KEY (observation_id, ordinal)
    );

    CREATE TABLE vertebrate_image (
        id             UUID PRIMARY KEY,
        parent_rank    VARCHAR(16)  NOT NULL,                     -- ORDER|FAMILY|GENUS|SPECIES
        parent_name    VARCHAR(64)  NOT NULL,                     -- polymorphic rank ref, no FK
        date_added     TIMESTAMPTZ  NOT NULL,
        photo_id       UUID         NOT NULL,   -- soft ref to photo.id (photos domain), no FK
        observation_id UUID REFERENCES vertebrate_observation(id)      -- nullable
    );

    RAISE NOTICE 'added the vertebrate sightings and photos tables';
END
$photos$;
