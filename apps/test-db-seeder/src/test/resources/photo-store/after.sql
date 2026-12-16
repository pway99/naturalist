-- The zone, ecology, insects, plants, arachnids and photos schemas as they stand once the 2026-12-16 one-off scripts and
-- the photo migration (PhotoMigration) have run: schema/<name>.sql as of b558e607, with photo_id in place of
-- resource_name and the photo table. A frozen copy (PhotoIdsMigrationIT, PhotoMigrationIT), so later changes to those
-- schema files do not change what the scripts and the migration are checked against. A later column is checked by its
-- own migration.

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

-- The dated photo gallery of a zone. The row is keyed by its own UUID, and the photo itself is stored once, in the photos
-- domain, and photo_id refers to it (a soft cross-domain reference, NO FK). taken_on is the day the photo shows the
-- zone, date_added when it was uploaded.
CREATE TABLE zone_photo (
    id            UUID         PRIMARY KEY,
    zone_id       BIGINT       NOT NULL REFERENCES zone_info (id),
    taken_on      DATE         NOT NULL,
    date_added    TIMESTAMPTZ  NOT NULL,
    photo_id      UUID         NOT NULL                -- soft ref to photo.id (photos domain), no FK
);

CREATE INDEX zone_photo_zone_idx ON zone_photo (zone_id);

-- ── schema/ecology.sql ──
-- Ecology journal schema: a naturalist's private sightings, stakeouts and stories. Every entity is keyed by a
-- surrogate UUID. A sighting's child row is keyed by its parent's UUID and an ordinal, so a list reads back in the
-- order it was written, and goes with its parent (ON DELETE CASCADE). Two children are entities of their own, with
-- their own UUID, and refuse to let their parent go (no cascade): a sighting photo (the photo itself is stored once in
-- the photos domain, referred to by photo_id, and released after the row, which is removed first, after the
-- participants it shows, which are rows of their own) and a stakeout find (the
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
    photo_id      UUID         NOT NULL                             -- soft ref to photo.id (photos domain), no FK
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

-- ── schema/insects.sql ──
-- Insects domain schema. The rank chain (order to family to genus to species) is a real numeric FK
-- at every rung, and every rank carries a nullable clade placed_in slug (no FK). Cross-rank
-- attachments (rank + slug pairs, up to 96 chars to hold a subspecies slug) carry no FK. Cross-domain
-- and cross-kernel refs (observed_by naturalist, host/nectar plant slugs) are plain slug columns, no FK.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

DROP TABLE IF EXISTS insect_life_stage_nectar_source;
DROP TABLE IF EXISTS insect_life_stage_parasitoid_host;
DROP TABLE IF EXISTS insect_life_stage_chemistry_compound;
DROP TABLE IF EXISTS insect_life_stage_host_plant;
DROP TABLE IF EXISTS insect_life_stage_habitat_layer;
DROP TABLE IF EXISTS insect_life_stage_habitat_zone;
DROP TABLE IF EXISTS insect_life_stage_window;
DROP TABLE IF EXISTS insect_life_stage;
DROP TABLE IF EXISTS insect_image;
DROP TABLE IF EXISTS insect_observation_candidate;
DROP TABLE IF EXISTS insect_observation;
DROP TABLE IF EXISTS insect_functional_role_guild;
DROP TABLE IF EXISTS insect_functional_role;
DROP TABLE IF EXISTS insect_feature_assignment;
DROP TABLE IF EXISTS insect_feature;
DROP TABLE IF EXISTS insect_species_supporting_plant;
DROP TABLE IF EXISTS insect_species_habitat_layer;
DROP TABLE IF EXISTS insect_species_habitat_zone;
DROP TABLE IF EXISTS insect_species_protected_stage;
DROP TABLE IF EXISTS insect_species_common_name CASCADE;
DROP TABLE IF EXISTS insect_species CASCADE;
DROP TABLE IF EXISTS insect_genus_common_name CASCADE;
DROP TABLE IF EXISTS insect_genus CASCADE;
DROP TABLE IF EXISTS insect_family_common_name CASCADE;
DROP TABLE IF EXISTS insect_family CASCADE;
DROP TABLE IF EXISTS insect_order_common_name CASCADE;
DROP TABLE IF EXISTS insect_order CASCADE;

-- ── Rank chain ────────────────────────────────────────────────────────────────────────────
CREATE TABLE insect_order (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    taxonomic_order        VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE insect_order_common_name (
    order_id BIGINT       NOT NULL REFERENCES insect_order(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (order_id, label, locale)
);

CREATE TABLE insect_family (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    order_id               BIGINT       NOT NULL REFERENCES insect_order(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE insect_family_common_name (
    family_id BIGINT       NOT NULL REFERENCES insect_family(id),
    label     VARCHAR(128) NOT NULL,
    locale    VARCHAR(35)  NOT NULL,
    PRIMARY KEY (family_id, label, locale)
);

CREATE TABLE insect_genus (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    family_id              BIGINT       NOT NULL REFERENCES insect_family(id),
    taxonomic_genus        VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE insect_genus_common_name (
    genus_id BIGINT       NOT NULL REFERENCES insect_genus(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (genus_id, label, locale)
);

CREATE TABLE insect_species (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    genus_id               BIGINT       NOT NULL REFERENCES insect_genus(id),
    epithet                VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),
    sighting_notes         TEXT,
    -- ChemicalDefense (null group: present iff chem_mechanism non-null)
    chem_mechanism           TEXT,
    chem_source_compounds    TEXT,
    chem_aposematic_signal   TEXT,
    -- Voltinism (null group: present iff voltinism_pattern non-null)
    voltinism_pattern        VARCHAR(24),
    voltinism_notes          TEXT,
    -- HabitatProfile (null group: present iff a habitat_zone child row exists)
    habitat_moisture         VARCHAR(24),
    habitat_light            VARCHAR(24),
    -- HabitatRequirements (null group: present iff any req_* non-null)
    req_nectar_sources       TEXT,
    req_shelter              TEXT,
    req_prey_availability    TEXT,
    req_lighting             TEXT,
    req_elevation_range      TEXT,
    -- GardenConnections (null group: present iff a supporting_plant child row exists OR either text non-null)
    garden_relationship_to_other_beneficials TEXT,
    garden_natural_enemies   TEXT,
    -- BeneficialProfile (null group: present iff beneficial_significance non-null)
    beneficial_significance         TEXT,
    beneficial_pest_management_value TEXT,
    beneficial_ipm_notes            TEXT,
    -- EcologicalSignificance (null group: present iff any eco_* non-null)
    eco_indicator_value      TEXT,
    eco_food_web_position    TEXT,
    eco_regional_context     TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE insect_species_common_name (
    species_id BIGINT       NOT NULL REFERENCES insect_species(id),
    label      VARCHAR(128) NOT NULL,
    locale     VARCHAR(35)  NOT NULL,
    PRIMARY KEY (species_id, label, locale)
);
CREATE TABLE insect_species_protected_stage (
    species_id BIGINT      NOT NULL REFERENCES insect_species(id),
    stage_kind VARCHAR(16) NOT NULL,
    PRIMARY KEY (species_id, stage_kind)
);
CREATE TABLE insect_species_habitat_zone (
    species_id BIGINT      NOT NULL REFERENCES insect_species(id),
    zone       VARCHAR(24) NOT NULL,
    PRIMARY KEY (species_id, zone)
);
CREATE TABLE insect_species_habitat_layer (
    species_id BIGINT      NOT NULL REFERENCES insect_species(id),
    layer      VARCHAR(24) NOT NULL,
    PRIMARY KEY (species_id, layer)
);
CREATE TABLE insect_species_supporting_plant (
    species_id BIGINT  NOT NULL REFERENCES insect_species(id),
    ordinal    INTEGER NOT NULL,
    plant      TEXT    NOT NULL,
    PRIMARY KEY (species_id, ordinal)
);

-- ── Cross-rank surrogate-UUID entities ──────────────────────────────────────────────────────
CREATE TABLE insect_feature (
    id    UUID PRIMARY KEY,
    value VARCHAR(255) NOT NULL UNIQUE
);
CREATE TABLE insect_feature_assignment (
    id         UUID PRIMARY KEY,
    feature_id UUID        NOT NULL REFERENCES insect_feature(id),
    rank       VARCHAR(16) NOT NULL,
    rank_name  VARCHAR(96) NOT NULL,
    ordinal    INTEGER     NOT NULL,
    UNIQUE (feature_id, rank_name)
);

CREATE TABLE insect_functional_role (
    id          UUID PRIMARY KEY,
    parent_rank VARCHAR(16) NOT NULL,
    parent_name VARCHAR(96) NOT NULL UNIQUE,
    beneficial  BOOLEAN     NOT NULL
);
CREATE TABLE insect_functional_role_guild (
    role_id UUID        NOT NULL REFERENCES insect_functional_role(id),
    guild   VARCHAR(24) NOT NULL,
    PRIMARY KEY (role_id, guild)
);

CREATE TABLE insect_observation (
    id                       UUID PRIMARY KEY,
    observed_by              VARCHAR(128) NOT NULL,
    subject_rank             VARCHAR(16)  NOT NULL,
    subject                  VARCHAR(96)  NOT NULL,
    observed_on              TIMESTAMPTZ  NOT NULL,
    notes                    TEXT,
    location                 TEXT,
    area_lat                 INTEGER,
    area_lon                 INTEGER,
    identification_confidence DOUBLE PRECISION,
    identification_evidence  TEXT,
    CONSTRAINT insect_observation_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL))
);
CREATE TABLE insect_observation_candidate (
    observation_id  UUID             NOT NULL REFERENCES insect_observation(id),
    ordinal         INTEGER          NOT NULL,
    scientific_name TEXT             NOT NULL,
    common_name     TEXT,
    confidence      DOUBLE PRECISION,
    PRIMARY KEY (observation_id, ordinal)
);

CREATE TABLE insect_image (
    id             UUID PRIMARY KEY,
    parent_rank    VARCHAR(16)  NOT NULL,
    parent_name    VARCHAR(96)  NOT NULL,
    date_added     TIMESTAMPTZ  NOT NULL,
    photo_id       UUID         NOT NULL,   -- soft ref to photo.id (photos domain), no FK
    observation_id UUID REFERENCES insect_observation(id)
);

-- ── Life stages (sealed NamedEntity, single-table inheritance over egg/larva/pupa/adult) ─────
CREATE TABLE insect_life_stage (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(80) NOT NULL UNIQUE,
    stage_kind             VARCHAR(16) NOT NULL,        -- EGG|LARVA|PUPA|ADULT
    parent_rank            VARCHAR(16) NOT NULL,
    parent_name            VARCHAR(96) NOT NULL,        -- cross-rank InsectRankName, no FK
    -- StagePhenology (non-null, windows in child table)
    phenology_notes        TEXT,
    -- StageHabitat (non-null, zones/layers in child tables)
    habitat_moisture       VARCHAR(24),
    habitat_light          VARCHAR(24),
    habitat_substrate      TEXT,
    habitat_microclimate   TEXT,
    habitat_spatial_notes  TEXT,
    -- StageChemistryRole (nullable)
    chemistry_role         VARCHAR(24),
    chemistry_notes        TEXT,
    -- EggStage
    egg_color_progression      TEXT,
    egg_laying_pattern         TEXT,
    egg_adaptive_significance  TEXT,
    -- LarvaStage (hostPlants/parasitoidHosts in child tables)
    larva_feeding_strategy     VARCHAR(16),
    larva_remarkable_behavior  TEXT,
    larva_instar_progression   TEXT,
    -- PupaStage (DiapauseRegulation flattened: kind + two generic permit fields)
    pupa_appearance            TEXT,
    pupa_adaptive_significance TEXT,
    diapause_kind              VARCHAR(24),
    diapause_field_a           TEXT,
    diapause_field_b           TEXT,
    -- AdultStage (nectarSources in child table)
    adult_feeding_habit        VARCHAR(16),
    adult_ecological_role      TEXT,
    adult_lifespan             TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE insect_life_stage_window (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    ordinal       INTEGER     NOT NULL,
    onset         VARCHAR(10) NOT NULL,                 -- MonthDay --MM-DD
    peak          VARCHAR(10),                          -- nullable
    tail          VARCHAR(10) NOT NULL,
    cohort_label  TEXT,
    PRIMARY KEY (life_stage_id, ordinal)
);
CREATE TABLE insect_life_stage_habitat_zone (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    zone          VARCHAR(24) NOT NULL,
    PRIMARY KEY (life_stage_id, zone)
);
CREATE TABLE insect_life_stage_habitat_layer (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    layer         VARCHAR(24) NOT NULL,
    PRIMARY KEY (life_stage_id, layer)
);
CREATE TABLE insect_life_stage_chemistry_compound (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    ordinal       INTEGER     NOT NULL,
    compound_name VARCHAR(96) NOT NULL,                 -- cross-domain chemistry slug, no FK
    PRIMARY KEY (life_stage_id, ordinal)
);
CREATE TABLE insect_life_stage_host_plant (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    ordinal       INTEGER     NOT NULL,
    plant_name    VARCHAR(96) NOT NULL,                 -- cross-domain plants slug, no FK
    PRIMARY KEY (life_stage_id, ordinal)
);
CREATE TABLE insect_life_stage_parasitoid_host (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    ordinal       INTEGER     NOT NULL,
    species_name  VARCHAR(96) NOT NULL,                 -- insect species slug, no FK (parity)
    PRIMARY KEY (life_stage_id, ordinal)
);
CREATE TABLE insect_life_stage_nectar_source (
    life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
    ordinal       INTEGER     NOT NULL,
    plant_name    VARCHAR(96) NOT NULL,                 -- cross-domain plants slug, no FK
    PRIMARY KEY (life_stage_id, ordinal)
);

-- ── Cross-domain catalog search: token view + trigram indexes ──────────────────────────────
CREATE OR REPLACE VIEW insect_catalog_token AS
      SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'insects' AS domain, 'insect-order'   AS entity_type FROM insect_order o
UNION ALL SELECT o.taxonomic_order, o.name, false, 'insects', 'insect-order'   FROM insect_order o
UNION ALL SELECT cn.label, o.name, false, 'insects', 'insect-order'   FROM insect_order_common_name  cn JOIN insect_order  o ON cn.order_id  = o.id
UNION ALL SELECT f.name, f.name, true,  'insects', 'insect-family'  FROM insect_family f
UNION ALL SELECT f.taxonomic_family, f.name, false, 'insects', 'insect-family'  FROM insect_family f
UNION ALL SELECT cn.label, f.name, false, 'insects', 'insect-family'  FROM insect_family_common_name cn JOIN insect_family f ON cn.family_id = f.id
UNION ALL SELECT g.name, g.name, true,  'insects', 'insect-genus'   FROM insect_genus g
UNION ALL SELECT g.taxonomic_genus, g.name, false, 'insects', 'insect-genus'   FROM insect_genus g
UNION ALL SELECT cn.label, g.name, false, 'insects', 'insect-genus'   FROM insect_genus_common_name  cn JOIN insect_genus  g ON cn.genus_id  = g.id
UNION ALL SELECT s.name, s.name, true,  'insects', 'insect-species' FROM insect_species s
UNION ALL SELECT s.epithet, s.name, false, 'insects', 'insect-species' FROM insect_species s
UNION ALL SELECT cn.label, s.name, false, 'insects', 'insect-species' FROM insect_species_common_name cn JOIN insect_species s ON cn.species_id = s.id;

-- Operator class is schema-qualified (public.gin_trgm_ops) rather than relying on search_path:
-- InsectsSchemaDriftIT applies this DDL with search_path restricted to an isolated scratch
-- schema, and pg_trgm (installed once, database-wide) lives in "public".
CREATE INDEX IF NOT EXISTS insect_order_name_trgm   ON insect_order   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_family_name_trgm  ON insect_family  USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_genus_name_trgm   ON insect_genus   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_species_name_trgm ON insect_species USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_species_cn_trgm   ON insect_species_common_name USING gin (lower(label) public.gin_trgm_ops);
-- The token view also searches each rank's scientific name, the species epithet, and every rank's
-- common-name labels, so those columns need their own trigram indexes too (search matches
-- `lower(token) LIKE '%q%'`, so each index is on `lower(<col>)`).
CREATE INDEX IF NOT EXISTS insect_order_taxo_trgm    ON insect_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_family_taxo_trgm   ON insect_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_genus_taxo_trgm    ON insect_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_species_epithet_trgm ON insect_species USING gin (lower(epithet)        public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_order_cn_trgm      ON insect_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_family_cn_trgm     ON insect_family_common_name USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS insect_genus_cn_trgm      ON insect_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);

-- ── schema/plants.sql ──
-- Plants domain schema. The rank chain (order to family to genus to species) is a real numeric
-- FK at every rung. Cross-rank attachments (plant_rank + slug pairs) carry NO FK (polymorphic
-- over four rank tables). Cross-domain and cross-kernel refs (compound_name, observed_by,
-- bioregion, placed_in) are plain slug columns with NO FK.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

DROP TABLE IF EXISTS phytochemical_constituent_tissue;
DROP TABLE IF EXISTS phytochemical_constituent_role;
DROP TABLE IF EXISTS phytochemical_constituent;
DROP TABLE IF EXISTS seed_lineage;
DROP TABLE IF EXISTS cultivar;
DROP TABLE IF EXISTS plant_program;
DROP TABLE IF EXISTS plant_image;
DROP TABLE IF EXISTS plant_observation_candidate;
DROP TABLE IF EXISTS plant_observation;
DROP TABLE IF EXISTS plant_feature_assignment;
DROP TABLE IF EXISTS plant_feature;
DROP TABLE IF EXISTS plant_ecological_role_role;
DROP TABLE IF EXISTS plant_ecological_role;
DROP TABLE IF EXISTS plant_species_native_bioregion;
DROP TABLE IF EXISTS plant_species_common_name CASCADE;
DROP TABLE IF EXISTS plant_species CASCADE;
DROP TABLE IF EXISTS plant_genus_common_name CASCADE;
DROP TABLE IF EXISTS plant_genus CASCADE;
DROP TABLE IF EXISTS plant_family_common_name CASCADE;
DROP TABLE IF EXISTS plant_family CASCADE;
DROP TABLE IF EXISTS plant_order_common_name CASCADE;
DROP TABLE IF EXISTS plant_order CASCADE;

-- ── Rank chain ────────────────────────────────────────────────────────────────────────────
CREATE TABLE plant_order (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    taxonomic_order        VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),                       -- clade name, no FK
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE plant_order_common_name (
    order_id BIGINT       NOT NULL REFERENCES plant_order(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (order_id, label, locale)
);

CREATE TABLE plant_family (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    order_id               BIGINT       NOT NULL REFERENCES plant_order(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE plant_family_common_name (
    family_id BIGINT       NOT NULL REFERENCES plant_family(id),
    label     VARCHAR(128) NOT NULL,
    locale    VARCHAR(35)  NOT NULL,
    PRIMARY KEY (family_id, label, locale)
);

CREATE TABLE plant_genus (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    family_id              BIGINT       NOT NULL REFERENCES plant_family(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    taxonomic_genus        VARCHAR(128) NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE plant_genus_common_name (
    genus_id BIGINT       NOT NULL REFERENCES plant_genus(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (genus_id, label, locale)
);

CREATE TABLE plant_species (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    genus_id               BIGINT       NOT NULL REFERENCES plant_genus(id),
    epithet                VARCHAR(128) NOT NULL,
    growth_habit           VARCHAR(32)  NOT NULL,
    life_cycle             VARCHAR(32)  NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE plant_species_common_name (
    species_id BIGINT       NOT NULL REFERENCES plant_species(id),
    label      VARCHAR(128) NOT NULL,
    locale     VARCHAR(35)  NOT NULL,
    PRIMARY KEY (species_id, label, locale)
);
CREATE TABLE plant_species_native_bioregion (
    species_id BIGINT      NOT NULL REFERENCES plant_species(id),
    bioregion  VARCHAR(64) NOT NULL,                          -- biogeography slug, no FK
    PRIMARY KEY (species_id, bioregion)
);

-- ── Cross-rank surrogate-UUID entities ──────────────────────────────────────────────────────
CREATE TABLE plant_ecological_role (
    id         UUID PRIMARY KEY,
    plant_rank VARCHAR(16) NOT NULL,                          -- ORDER|FAMILY|GENUS|SPECIES
    plant_name VARCHAR(64) NOT NULL,                          -- polymorphic rank ref, no FK
    UNIQUE (plant_rank, plant_name)
);
CREATE TABLE plant_ecological_role_role (
    role_id UUID        NOT NULL REFERENCES plant_ecological_role(id),
    role    VARCHAR(48) NOT NULL,
    PRIMARY KEY (role_id, role)
);

CREATE TABLE plant_feature (
    id    UUID PRIMARY KEY,
    value VARCHAR(255) NOT NULL UNIQUE
);
CREATE TABLE plant_feature_assignment (
    id         UUID PRIMARY KEY,
    feature_id UUID        NOT NULL REFERENCES plant_feature(id),
    rank       VARCHAR(16) NOT NULL,                          -- ORDER|FAMILY|GENUS|SPECIES
    rank_name  VARCHAR(64) NOT NULL,                          -- polymorphic rank ref, no FK
    ordinal    INTEGER     NOT NULL,
    UNIQUE (feature_id, rank_name)
);

CREATE TABLE plant_observation (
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
    CONSTRAINT plant_observation_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL))
);
CREATE TABLE plant_observation_candidate (
    observation_id  UUID             NOT NULL REFERENCES plant_observation(id),
    ordinal         INTEGER          NOT NULL,
    scientific_name TEXT             NOT NULL,
    common_name     TEXT,
    confidence      DOUBLE PRECISION,                   -- nullable: an unscored runner-up
    PRIMARY KEY (observation_id, ordinal)
);

CREATE TABLE plant_image (
    id             UUID PRIMARY KEY,
    parent_rank    VARCHAR(16)  NOT NULL,                     -- ORDER|FAMILY|GENUS|SPECIES
    parent_name    VARCHAR(64)  NOT NULL,                     -- polymorphic rank ref, no FK
    date_added     TIMESTAMPTZ  NOT NULL,
    photo_id       UUID         NOT NULL,   -- soft ref to photo.id (photos domain), no FK
    observation_id UUID REFERENCES plant_observation(id)      -- nullable
);

-- ── Sub-context NamedEntities ───────────────────────────────────────────────────────────────
CREATE TABLE cultivar (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    plant_species_id       BIGINT       NOT NULL REFERENCES plant_species(id),
    common_name            VARCHAR(128) NOT NULL,
    variety_type           VARCHAR(32)  NOT NULL,
    fruit_type             VARCHAR(32),                       -- nullable
    seed_saving_policy     VARCHAR(32)  NOT NULL,
    seed_source            TEXT,
    garden_notes           TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university   TEXT NOT NULL
);

CREATE TABLE seed_lineage (
    id                               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                             VARCHAR(64)  NOT NULL UNIQUE,
    cultivar_id                      BIGINT       NOT NULL REFERENCES cultivar(id),
    adaptation_start_year            INTEGER      NOT NULL,
    selection_criteria               TEXT,
    notes                            TEXT,
    provenance_originator            VARCHAR(128) NOT NULL,
    provenance_origin_location       VARCHAR(128) NOT NULL,
    provenance_estimated_generations INTEGER      NOT NULL,
    provenance_source_notes          TEXT,
    description_preschool            TEXT NOT NULL,
    description_elementary           TEXT NOT NULL,
    description_secondary            TEXT NOT NULL,
    description_university            TEXT NOT NULL
);

CREATE TABLE plant_program (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64) NOT NULL UNIQUE,
    plant_rank             VARCHAR(16) NOT NULL,              -- ORDER|FAMILY|GENUS|SPECIES
    plant_name             VARCHAR(64) NOT NULL,              -- polymorphic rank ref, no FK
    program_constraint     TEXT,                              -- 'constraint' is a reserved word
    notes                  TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university   TEXT NOT NULL
);

CREATE TABLE phytochemical_constituent (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(129) NOT NULL UNIQUE,      -- <plant-slug>-<compound-slug>
    plant_rank             VARCHAR(16)  NOT NULL,             -- ORDER|FAMILY|GENUS|SPECIES
    plant_name             VARCHAR(64)  NOT NULL,             -- polymorphic rank ref, no FK
    compound_name          VARCHAR(96)  NOT NULL,             -- chemistry compound slug, no FK
    category               VARCHAR(48)  NOT NULL,
    induction              VARCHAR(32)  NOT NULL,
    notes                  TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university   TEXT NOT NULL
);
CREATE TABLE phytochemical_constituent_role (
    constituent_id BIGINT      NOT NULL REFERENCES phytochemical_constituent(id),
    role_kind      VARCHAR(48) NOT NULL,
    PRIMARY KEY (constituent_id, role_kind)
);
CREATE TABLE phytochemical_constituent_tissue (
    constituent_id BIGINT      NOT NULL REFERENCES phytochemical_constituent(id),
    tissue         VARCHAR(32) NOT NULL,
    PRIMARY KEY (constituent_id, tissue)
);

-- ── Cross-domain catalog search: token view + trigram indexes ──────────────────────────────
CREATE OR REPLACE VIEW plant_catalog_token AS
      SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'plants' AS domain, 'plant-order'   AS entity_type FROM plant_order o
UNION ALL SELECT o.taxonomic_order, o.name, false, 'plants', 'plant-order'   FROM plant_order o
UNION ALL SELECT cn.label, o.name, false, 'plants', 'plant-order'   FROM plant_order_common_name  cn JOIN plant_order  o ON cn.order_id  = o.id
UNION ALL SELECT f.name, f.name, true,  'plants', 'plant-family'  FROM plant_family f
UNION ALL SELECT f.taxonomic_family, f.name, false, 'plants', 'plant-family'  FROM plant_family f
UNION ALL SELECT cn.label, f.name, false, 'plants', 'plant-family'  FROM plant_family_common_name cn JOIN plant_family f ON cn.family_id = f.id
UNION ALL SELECT g.name, g.name, true,  'plants', 'plant-genus'   FROM plant_genus g
UNION ALL SELECT g.taxonomic_genus, g.name, false, 'plants', 'plant-genus'   FROM plant_genus g
UNION ALL SELECT cn.label, g.name, false, 'plants', 'plant-genus'   FROM plant_genus_common_name  cn JOIN plant_genus  g ON cn.genus_id  = g.id
UNION ALL SELECT s.name, s.name, true,  'plants', 'plant-species' FROM plant_species s
UNION ALL SELECT s.epithet, s.name, false, 'plants', 'plant-species' FROM plant_species s
UNION ALL SELECT cn.label, s.name, false, 'plants', 'plant-species' FROM plant_species_common_name cn JOIN plant_species s ON cn.species_id = s.id;

-- Operator class is schema-qualified (public.gin_trgm_ops) rather than relying on search_path:
-- the schema-drift IT applies this DDL with search_path restricted to an isolated scratch
-- schema, and pg_trgm (installed once, database-wide) lives in "public".
CREATE INDEX IF NOT EXISTS plant_order_name_trgm   ON plant_order   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_family_name_trgm  ON plant_family  USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_genus_name_trgm   ON plant_genus   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_species_name_trgm ON plant_species USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_species_cn_trgm   ON plant_species_common_name USING gin (lower(label) public.gin_trgm_ops);
-- The token view also searches each rank's scientific name, the species epithet, and every rank's
-- common-name labels, so those columns need their own trigram indexes too (search matches
-- `lower(token) LIKE '%q%'`, so each index is on `lower(<col>)`).
CREATE INDEX IF NOT EXISTS plant_order_taxo_trgm    ON plant_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_family_taxo_trgm   ON plant_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_genus_taxo_trgm    ON plant_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_species_epithet_trgm ON plant_species USING gin (lower(epithet)        public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_order_cn_trgm      ON plant_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_family_cn_trgm     ON plant_family_common_name USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS plant_genus_cn_trgm      ON plant_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);

-- ── schema/arachnids.sql ──
-- Arachnids domain schema. The rank chain (order to family to genus to species) is a real numeric
-- FK at every rung. Cross-rank attachments (arachnid_rank + slug pairs) carry NO FK (polymorphic
-- over four rank tables). Cross-domain and cross-kernel refs (observed_by, placed_in) are plain
-- slug columns with NO FK.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

DROP TABLE IF EXISTS arachnid_image;
DROP TABLE IF EXISTS arachnid_observation_candidate;
DROP TABLE IF EXISTS arachnid_observation;
DROP TABLE IF EXISTS arachnid_species_common_name CASCADE;
DROP TABLE IF EXISTS arachnid_species CASCADE;
DROP TABLE IF EXISTS arachnid_genus_common_name CASCADE;
DROP TABLE IF EXISTS arachnid_genus CASCADE;
DROP TABLE IF EXISTS arachnid_family_common_name CASCADE;
DROP TABLE IF EXISTS arachnid_family CASCADE;
DROP TABLE IF EXISTS arachnid_order_common_name CASCADE;
DROP TABLE IF EXISTS arachnid_order CASCADE;

-- ── Rank chain ────────────────────────────────────────────────────────────────────────────
CREATE TABLE arachnid_order (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    taxonomic_order        VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),                       -- clade name, no FK
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE arachnid_order_common_name (
    order_id BIGINT       NOT NULL REFERENCES arachnid_order(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (order_id, label, locale)
);

CREATE TABLE arachnid_family (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    order_id               BIGINT       NOT NULL REFERENCES arachnid_order(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    hunting_strategy       VARCHAR(32)  NOT NULL,            -- HuntingStrategy enum name
    sighting_notes         TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE arachnid_family_common_name (
    family_id BIGINT       NOT NULL REFERENCES arachnid_family(id),
    label     VARCHAR(128) NOT NULL,
    locale    VARCHAR(35)  NOT NULL,
    PRIMARY KEY (family_id, label, locale)
);

CREATE TABLE arachnid_genus (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    family_id              BIGINT       NOT NULL REFERENCES arachnid_family(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    taxonomic_genus        VARCHAR(128) NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE arachnid_genus_common_name (
    genus_id BIGINT       NOT NULL REFERENCES arachnid_genus(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (genus_id, label, locale)
);

CREATE TABLE arachnid_species (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    genus_id               BIGINT       NOT NULL REFERENCES arachnid_genus(id),
    epithet                VARCHAR(128) NOT NULL,
    hunting_strategy       VARCHAR(32),                      -- nullable: inherits the family's
    sighting_notes         TEXT,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL
);
CREATE TABLE arachnid_species_common_name (
    species_id BIGINT       NOT NULL REFERENCES arachnid_species(id),
    label      VARCHAR(128) NOT NULL,
    locale     VARCHAR(35)  NOT NULL,
    PRIMARY KEY (species_id, label, locale)
);

-- ── Cross-rank surrogate-UUID entities ──────────────────────────────────────────────────────
CREATE TABLE arachnid_observation (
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
    CONSTRAINT arachnid_observation_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL))
);
CREATE TABLE arachnid_observation_candidate (
    observation_id  UUID             NOT NULL REFERENCES arachnid_observation(id),
    ordinal         INTEGER          NOT NULL,
    scientific_name TEXT             NOT NULL,
    common_name     TEXT,
    confidence      DOUBLE PRECISION,                   -- nullable: an unscored runner-up
    PRIMARY KEY (observation_id, ordinal)
);

CREATE TABLE arachnid_image (
    id             UUID PRIMARY KEY,
    parent_rank    VARCHAR(16)  NOT NULL,                     -- ORDER|FAMILY|GENUS|SPECIES
    parent_name    VARCHAR(64)  NOT NULL,                     -- polymorphic rank ref, no FK
    date_added     TIMESTAMPTZ  NOT NULL,
    photo_id       UUID         NOT NULL,   -- soft ref to photo.id (photos domain), no FK
    observation_id UUID REFERENCES arachnid_observation(id)      -- nullable
);

-- ── Cross-domain catalog search: token view + trigram indexes ──────────────────────────────
CREATE OR REPLACE VIEW arachnid_catalog_token AS
      SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'arachnids' AS domain, 'arachnid-order'   AS entity_type FROM arachnid_order o
UNION ALL SELECT o.taxonomic_order, o.name, false, 'arachnids', 'arachnid-order'   FROM arachnid_order o
UNION ALL SELECT cn.label, o.name, false, 'arachnids', 'arachnid-order'   FROM arachnid_order_common_name  cn JOIN arachnid_order  o ON cn.order_id  = o.id
UNION ALL SELECT f.name, f.name, true,  'arachnids', 'arachnid-family'  FROM arachnid_family f
UNION ALL SELECT f.taxonomic_family, f.name, false, 'arachnids', 'arachnid-family'  FROM arachnid_family f
UNION ALL SELECT cn.label, f.name, false, 'arachnids', 'arachnid-family'  FROM arachnid_family_common_name cn JOIN arachnid_family f ON cn.family_id = f.id
UNION ALL SELECT g.name, g.name, true,  'arachnids', 'arachnid-genus'   FROM arachnid_genus g
UNION ALL SELECT g.taxonomic_genus, g.name, false, 'arachnids', 'arachnid-genus'   FROM arachnid_genus g
UNION ALL SELECT cn.label, g.name, false, 'arachnids', 'arachnid-genus'   FROM arachnid_genus_common_name  cn JOIN arachnid_genus  g ON cn.genus_id  = g.id
UNION ALL SELECT s.name, s.name, true,  'arachnids', 'arachnid-species' FROM arachnid_species s
UNION ALL SELECT s.epithet, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s
UNION ALL SELECT cn.label, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species_common_name cn JOIN arachnid_species s ON cn.species_id = s.id;

-- Operator class is schema-qualified (public.gin_trgm_ops) rather than relying on search_path:
-- the schema-drift IT applies this DDL with search_path restricted to an isolated scratch
-- schema, and pg_trgm (installed once, database-wide) lives in "public".
CREATE INDEX IF NOT EXISTS arachnid_order_name_trgm   ON arachnid_order   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_family_name_trgm  ON arachnid_family  USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_genus_name_trgm   ON arachnid_genus   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_species_name_trgm ON arachnid_species USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_species_cn_trgm   ON arachnid_species_common_name USING gin (lower(label) public.gin_trgm_ops);
-- The token view also searches each rank's scientific name, the species epithet, and every rank's
-- common-name labels, so those columns need their own trigram indexes too (search matches
-- `lower(token) LIKE '%q%'`, so each index is on `lower(<col>)`).
CREATE INDEX IF NOT EXISTS arachnid_order_taxo_trgm    ON arachnid_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_family_taxo_trgm   ON arachnid_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_genus_taxo_trgm    ON arachnid_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_species_epithet_trgm ON arachnid_species USING gin (lower(epithet)        public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_order_cn_trgm      ON arachnid_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_family_cn_trgm     ON arachnid_family_common_name USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS arachnid_genus_cn_trgm      ON arachnid_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);

-- ── schema/photos.sql ──
-- Photos schema: every stored photo, once. The row is keyed by its own UUID, and the bytes live in the image store, in
-- the photos space, under file_name. The journal, zones and the organism pages refer to a photo by this id and never
-- copy its bytes. owner_name is a soft cross-domain reference (the naturalists domain owns it), so it is a plain
-- column with NO FK. It is null only for a public catalogue photo, which the CHECK holds.

DROP TABLE IF EXISTS photo;

CREATE TABLE photo (
    id         UUID         PRIMARY KEY,
    owner_name VARCHAR(64),                    -- nullable soft ref to the naturalist's name, no FK
    added_on   TIMESTAMPTZ  NOT NULL,
    file_name  VARCHAR(255) NOT NULL,
    visibility VARCHAR(16)  NOT NULL,
    CONSTRAINT photo_owned_or_public CHECK (owner_name IS NOT NULL OR visibility = 'PUBLIC')
);

