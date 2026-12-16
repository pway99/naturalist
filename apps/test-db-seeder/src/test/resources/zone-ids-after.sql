-- The zone, ecology, garden, soil and sensors schemas as they stood once deploy/migrations/2026-12-14-zone-ids.sql and
-- 2026-12-15-zone-ownership.sql had run: schema/<name>.sql as of 0781b605, the commit before the journal and zone photos
-- moved to the photo store. A frozen copy (ZoneIdsMigrationIT), so later changes to those schema files do not change what
-- the one-off scripts are checked against. A later column is checked by its own migration (2026-12-16-journal-zone-
-- photo-ids.sql moved sighting_photo and zone_photo to photo_id).

-- ── schema/zone.sql ──
-- Zone catalogue schema: the zones and their sub-zones. A sub-zone belongs to its zone (a real FK on the zone's numeric id, so a
-- sub-zone never outlives or precedes it). soil_profile_name is a soft cross-domain reference (soil owns
-- it, and the zone domain may not depend on soil), so it is a plain nullable column with NO FK. The pest
-- pressure history is a value-object list that is only ever read and written with its sub-zone, so it is
-- stored with it as a JSON array in a TEXT column.

DROP TABLE IF EXISTS zone_photo;
DROP TABLE IF EXISTS zone_share;
DROP TABLE IF EXISTS sub_zone;
DROP TABLE IF EXISTS zone_info;

CREATE TABLE zone_info (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zone_id UUID        NOT NULL UNIQUE,
    name   VARCHAR(64) NOT NULL,
    type    VARCHAR(16) NOT NULL,
    owner_name VARCHAR(64) NOT NULL,
    sharing    VARCHAR(16) NOT NULL
);

-- A name is unique per owner whatever its case: "Meadow" and "meadow" are one name.
CREATE UNIQUE INDEX zone_info_owner_name_key ON zone_info (owner_name, lower(name));

-- Who a zone is shared with by name, beyond its owner and EVERYONE. Step 2 of the zone ownership work reads it.
CREATE TABLE zone_share (
    zone_id         BIGINT      NOT NULL REFERENCES zone_info (id),
    naturalist_name VARCHAR(64) NOT NULL,
    UNIQUE (zone_id, naturalist_name)
);

CREATE TABLE sub_zone (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                  VARCHAR(64) NOT NULL UNIQUE,
    parent_zone_id        BIGINT      NOT NULL REFERENCES zone_info (id),
    position              VARCHAR(16) NOT NULL,
    area_sqft             NUMERIC     NOT NULL,
    surface_habitat_risk  VARCHAR(16) NOT NULL,
    soil_profile_name     VARCHAR(64),                  -- nullable soft ref to soil_profile_info.name, no FK
    pest_pressure_history TEXT        NOT NULL DEFAULT '[]'
);

CREATE INDEX sub_zone_parent_zone_id_idx ON sub_zone (parent_zone_id);

-- The dated photo gallery of a zone. The row is keyed by its own UUID, and the bytes live in the image store, in the zone
-- space, under resource_name. taken_on is the day the photo shows the zone, date_added when it was uploaded.
CREATE TABLE zone_photo (
    id            UUID         PRIMARY KEY,
    zone_id       BIGINT       NOT NULL REFERENCES zone_info (id),
    taken_on      DATE         NOT NULL,
    date_added    TIMESTAMPTZ  NOT NULL,
    resource_name VARCHAR(255) NOT NULL
);

CREATE INDEX zone_photo_zone_idx ON zone_photo (zone_id);

-- ── schema/ecology.sql ──
-- Ecology journal schema: a naturalist's private sightings, stakeouts and stories. Every entity is keyed by a
-- surrogate UUID. A sighting's child row is keyed by its parent's UUID and an ordinal, so a list reads back in the
-- order it was written, and goes with its parent (ON DELETE CASCADE). Two children are entities of their own, with
-- their own UUID, and refuse to let their parent go (no cascade): a sighting photo (its bytes live in the image store
-- and are removed first, after the participants it shows, which are rows of their own) and a stakeout find (the
-- stakeout is deleted as a unit, its finds first, and they read back in id order, UUIDv7 being time-ordered). A story's
-- links to sightings and stakeouts cascade from both sides. The naturalist, the zone and sub-zone, and every participant reference (flat domain / rank / name columns, rebuilt
-- through the participant codec) belong to other domains: soft references, no FK.

-- story_watch, watch_found and watch are the tables stakeouts replaced (2026-12-14), dropped so a database seeded
-- before then is left with none of them.
DROP TABLE IF EXISTS story_watch;
DROP TABLE IF EXISTS watch_found;
DROP TABLE IF EXISTS watch;
DROP TABLE IF EXISTS story_stakeout;
DROP TABLE IF EXISTS story_sighting;
DROP TABLE IF EXISTS story;
DROP TABLE IF EXISTS sighting_photo_subject;
DROP TABLE IF EXISTS sighting_photo;
DROP TABLE IF EXISTS stakeout_find;
DROP TABLE IF EXISTS stakeout;
DROP TABLE IF EXISTS sighting_candidate;
DROP TABLE IF EXISTS sighting_interaction;
DROP TABLE IF EXISTS sighting_participant;
DROP TABLE IF EXISTS sighting;

CREATE TABLE sighting (
    id                        UUID PRIMARY KEY,
    observed_by               VARCHAR(128)     NOT NULL,        -- naturalist slug, no FK
    observed_on               TIMESTAMPTZ      NOT NULL,
    zone_id                   UUID,                             -- soft ref to zone_info.zone_id, no FK
    sub_zone_name             VARCHAR(64),                      -- soft ref to sub_zone.name, no FK
    area_lat                  INTEGER,                          -- GridCell latIndex, null together with area_lon
    area_lon                  INTEGER,
    notes                     TEXT,
    identification_confidence DOUBLE PRECISION,                 -- null group: absent when no Identification
    identification_evidence   TEXT,
    CONSTRAINT sighting_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
    CONSTRAINT sighting_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL)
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

CREATE TABLE sighting_photo_subject (
    photo_id       UUID         NOT NULL REFERENCES sighting_photo (id),   -- no cascade: tags go first
    ordinal        INTEGER      NOT NULL,                                  -- read back in order
    subject_domain VARCHAR(64)  NOT NULL,
    subject_rank   VARCHAR(32)  NOT NULL,
    subject_name   VARCHAR(128) NOT NULL,
    PRIMARY KEY (photo_id, ordinal),
    UNIQUE (photo_id, subject_domain, subject_rank, subject_name)
);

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
    zone_id          UUID,                                      -- soft ref to zone_info.zone_id, no FK
    sub_zone_name    VARCHAR(64),
    area_lat         INTEGER,
    area_lon         INTEGER,
    notes            TEXT,
    CONSTRAINT stakeout_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
    CONSTRAINT stakeout_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL)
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

CREATE TABLE story_stakeout (
    story_id    UUID    NOT NULL REFERENCES story (id) ON DELETE CASCADE,
    stakeout_id UUID    NOT NULL REFERENCES stakeout (id) ON DELETE CASCADE,
    ordinal     INTEGER NOT NULL,
    PRIMARY KEY (story_id, ordinal)
);
CREATE INDEX story_stakeout_stakeout_idx ON story_stakeout (stakeout_id);

-- ── schema/garden.sql ──
-- Garden domain schema. A single flat table with NO foreign keys: plantName is a polymorphic
-- rank ref (stays slug even though plants is on RDBMS), zone/subzone belong to the zone skeleton
-- (no rdbms yet), and cultivar is a cross-domain plants slug. All references are plain columns.

DROP TABLE IF EXISTS planting;

CREATE TABLE planting (
    id            UUID PRIMARY KEY,
    plant_rank    VARCHAR(16),                 -- nullable (ORDER|FAMILY|GENUS|SPECIES)
    plant_name    VARCHAR(64),                 -- nullable polymorphic plant rank slug, no FK
    cultivar_name VARCHAR(64),                 -- nullable cultivar slug, no FK
    zone_id       UUID        NOT NULL,        -- soft ref to zone_info.zone_id, no FK
    sub_zone_name VARCHAR(64),                 -- nullable zone slug, no FK
    plant_count   INTEGER,                     -- nullable
    planted_date  DATE NOT NULL,
    removed_date  DATE,                         -- nullable
    notes         TEXT                          -- nullable
);

-- ── schema/soil.sql ──
-- Soil domain schema. Cross-entity references are SOFT (the in-memory TestEntitySources declare no
-- foreign-key constraints, and the contracts insert observations against random/non-existent analyses):
-- soil_profile_name and lab_analysis_id are plain columns with NO FK. The logical grain of each
-- observation family is enforced by a composite UNIQUE. Measurements store as unconstrained NUMERIC so
-- a BigDecimal round-trips at its exact scale.

DROP TABLE IF EXISTS soil_physical_characteristics;
DROP TABLE IF EXISTS reported_recommendation;
DROP TABLE IF EXISTS reported_optimum;
DROP TABLE IF EXISTS nutrient_reading;
DROP TABLE IF EXISTS lab_analysis_info;
DROP TABLE IF EXISTS soil_profile_info;

CREATE TABLE soil_profile_info (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(64) NOT NULL UNIQUE,
    zone_id       UUID        NOT NULL,        -- soft ref to zone_info.zone_id, no FK
    sub_zone_name VARCHAR(64)                  -- nullable zone slug, no FK
);

CREATE TABLE lab_analysis_info (
    id                          UUID PRIMARY KEY,
    soil_profile_name           VARCHAR(64) NOT NULL,   -- soft ref to soil_profile_info.name, no FK
    crop_type                   VARCHAR(48) NOT NULL,   -- garden CropTypeName slug, no FK
    sample_date                 DATE        NOT NULL,
    lab_id                      TEXT        NOT NULL,
    lab_sample_id               TEXT        NOT NULL,
    sample_depth_inches         NUMERIC,                -- nullable DepthInches
    notes                       TEXT,
    -- SamplingProtocol (nullable group: present iff sampling_tool non-null)
    sampling_subsample_count    INTEGER,
    sampling_tool               VARCHAR(16),
    sampling_compositing_method VARCHAR(16)
);

CREATE TABLE nutrient_reading (
    id              UUID PRIMARY KEY,
    nutrient_name   VARCHAR(48) NOT NULL,      -- NutrientName slug, no FK (no Nutrient entity)
    lab_analysis_id UUID        NOT NULL,      -- soft ref to lab_analysis_info.id, no FK
    value           NUMERIC     NOT NULL,
    unit            VARCHAR(24) NOT NULL,
    UNIQUE (nutrient_name, lab_analysis_id)
);

CREATE TABLE reported_optimum (
    id              UUID PRIMARY KEY,
    nutrient_name   VARCHAR(48) NOT NULL,
    lab_analysis_id UUID        NOT NULL,      -- soft ref, no FK
    -- OptimumRange (sealed, flattened): CLOSED|UPPER_BOUNDED|LOWER_BOUNDED|NOT_APPLICABLE
    range_shape     VARCHAR(16) NOT NULL,
    range_min       NUMERIC,                   -- set for CLOSED, LOWER_BOUNDED
    range_max       NUMERIC,                   -- set for CLOSED, UPPER_BOUNDED
    unit            VARCHAR(24) NOT NULL,
    UNIQUE (nutrient_name, lab_analysis_id)
);

CREATE TABLE reported_recommendation (
    id              UUID PRIMARY KEY,
    input_name      VARCHAR(48) NOT NULL,      -- RecommendedInputName slug, no FK
    lab_analysis_id UUID        NOT NULL,      -- soft ref, no FK
    -- RecommendedAmount (sealed, flattened): QUANTITY|NONE|BELOW_DETECTION_LIMIT
    amount_kind     VARCHAR(24) NOT NULL,
    amount_value    NUMERIC,                   -- Quantity.value (incl. 0) or BelowDetectionLimit.limit, null for NONE
    unit            VARCHAR(24) NOT NULL,
    route           VARCHAR(8),                -- nullable ApplicationRoute (SOIL|FOLIAR)
    UNIQUE (input_name, lab_analysis_id)
);

CREATE TABLE soil_physical_characteristics (
    id                                UUID PRIMARY KEY,
    lab_analysis_id                   UUID    NOT NULL UNIQUE,   -- soft ref, no FK (1:1 per analysis)
    cec_meq_per_100g                  NUMERIC NOT NULL,
    ph                                NUMERIC NOT NULL,
    ec_ds_per_meter                   NUMERIC NOT NULL,
    sar                               NUMERIC NOT NULL,
    limestone_pct                     NUMERIC NOT NULL,
    saturation_pct                    NUMERIC NOT NULL,
    -- CationBaseSaturation
    cbs_calcium_pct                   NUMERIC NOT NULL,
    cbs_magnesium_pct                 NUMERIC NOT NULL,
    cbs_potassium_pct                 NUMERIC NOT NULL,
    cbs_sodium_pct                    NUMERIC NOT NULL,
    cbs_hydrogen_pct                  NUMERIC NOT NULL,
    cbs_hydrogen_below_detection_limit BOOLEAN NOT NULL
);

-- ── schema/sensors.sql ──
-- Sensors schema: the soil sensors and their readings. A reading belongs to its sensor (a real FK on the sensor's numeric id, so a
-- reading never outlives or precedes it). zone_id and sub_zone_name are soft cross-domain references (zone owns
-- them, and a reading must be found by zone alone), so they are plain columns with NO FK. The reading's id is the
-- client-generated UUIDv7, so it is the primary key. The index on (zone_id, recorded_at) serves the one select
-- that finds the readings of a set of zones within a window.

DROP TABLE IF EXISTS sensor_reading;
DROP TABLE IF EXISTS sensor;

CREATE TABLE sensor (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                     VARCHAR(64) NOT NULL UNIQUE,
    model                    VARCHAR(16) NOT NULL,
    zone_id                  UUID        NOT NULL,             -- soft ref to zone_info.zone_id, no FK
    sub_zone_name            VARCHAR(64),                      -- nullable soft ref to sub_zone.name, no FK
    depth_inches             NUMERIC     NOT NULL,
    installed_date           DATE        NOT NULL,
    last_relocated_date      DATE,
    custom_calibration_mode  BOOLEAN     NOT NULL,
    ad_value_at_zero_moisture INTEGER,
    ad_value_at_saturation   INTEGER,
    notes                    TEXT
);

CREATE INDEX sensor_zone_id_idx ON sensor (zone_id);

CREATE TABLE sensor_reading (
    id                UUID             PRIMARY KEY,
    sensor_id         BIGINT           NOT NULL REFERENCES sensor (id),
    zone_id           UUID             NOT NULL,                -- soft ref to zone_info.zone_id, no FK
    sub_zone_name     VARCHAR(64),                              -- nullable soft ref to sub_zone.name, no FK
    recorded_at       TIMESTAMPTZ      NOT NULL,
    ad_value          INTEGER          NOT NULL,
    moisture_percent  NUMERIC          NOT NULL,
    ec_ds_per_meter   NUMERIC,
    temperature_celsius NUMERIC,
    notes             TEXT
);

CREATE INDEX sensor_reading_zone_id_recorded_at_idx ON sensor_reading (zone_id, recorded_at);
CREATE INDEX sensor_reading_sensor_id_idx ON sensor_reading (sensor_id);

