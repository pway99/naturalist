-- Vertebrates domain schema. The rank chain (order to family to genus to species) is a real numeric FK at every rung.
-- A fact names its rank by a (subject_rank, subject) pair with NO FK (it spans four rank tables), at most one of each
-- kind per rank. placed_in is a clade's name, another domain's, so it has NO FK either.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

DROP TABLE IF EXISTS vertebrate_image;
DROP TABLE IF EXISTS vertebrate_observation_candidate;
DROP TABLE IF EXISTS vertebrate_observation;
DROP TABLE IF EXISTS reptile_birth;
DROP TABLE IF EXISTS reptile_venom;
DROP TABLE IF EXISTS bird_nesting;
DROP TABLE IF EXISTS vertebrate_activity_time;
DROP TABLE IF EXISTS vertebrate_activity;
DROP TABLE IF EXISTS vertebrate_diet_food;
DROP TABLE IF EXISTS vertebrate_diet;
DROP TABLE IF EXISTS vertebrate_species_common_name CASCADE;
DROP TABLE IF EXISTS vertebrate_species CASCADE;
DROP TABLE IF EXISTS vertebrate_genus_common_name CASCADE;
DROP TABLE IF EXISTS vertebrate_genus CASCADE;
DROP TABLE IF EXISTS vertebrate_family_common_name CASCADE;
DROP TABLE IF EXISTS vertebrate_family CASCADE;
DROP TABLE IF EXISTS vertebrate_order_common_name CASCADE;
DROP TABLE IF EXISTS vertebrate_order CASCADE;

-- ── Rank chain ────────────────────────────────────────────────────────────────────────────
CREATE TABLE vertebrate_order (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    vertebrate_group       VARCHAR(16)  NOT NULL,             -- VertebrateGroup enum name: the order decides it
    taxonomic_order        VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),                       -- clade name, no FK
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX vertebrate_order_eol_page_id_uq ON vertebrate_order (eol_page_id);
CREATE TABLE vertebrate_order_common_name (
    order_id BIGINT       NOT NULL REFERENCES vertebrate_order(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (order_id, label, locale)
);

CREATE TABLE vertebrate_family (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    order_id               BIGINT       NOT NULL REFERENCES vertebrate_order(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    placed_in              VARCHAR(64),                       -- clade name, no FK
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX vertebrate_family_eol_page_id_uq ON vertebrate_family (eol_page_id);
CREATE TABLE vertebrate_family_common_name (
    family_id BIGINT       NOT NULL REFERENCES vertebrate_family(id),
    label     VARCHAR(128) NOT NULL,
    locale    VARCHAR(35)  NOT NULL,
    PRIMARY KEY (family_id, label, locale)
);

CREATE TABLE vertebrate_genus (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    family_id              BIGINT       NOT NULL REFERENCES vertebrate_family(id),
    taxonomic_family       VARCHAR(128) NOT NULL,
    taxonomic_genus        VARCHAR(128) NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX vertebrate_genus_eol_page_id_uq ON vertebrate_genus (eol_page_id);
CREATE TABLE vertebrate_genus_common_name (
    genus_id BIGINT       NOT NULL REFERENCES vertebrate_genus(id),
    label    VARCHAR(128) NOT NULL,
    locale   VARCHAR(35)  NOT NULL,
    PRIMARY KEY (genus_id, label, locale)
);

CREATE TABLE vertebrate_species (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    genus_id               BIGINT       NOT NULL REFERENCES vertebrate_genus(id),
    epithet                VARCHAR(128) NOT NULL,
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX vertebrate_species_eol_page_id_uq ON vertebrate_species (eol_page_id);
CREATE TABLE vertebrate_species_common_name (
    species_id BIGINT       NOT NULL REFERENCES vertebrate_species(id),
    label      VARCHAR(128) NOT NULL,
    locale     VARCHAR(35)  NOT NULL,
    PRIMARY KEY (species_id, label, locale)
);

-- ── Facts, each about one rank ─────────────────────────────────────────────────────────────
CREATE TABLE vertebrate_diet (
    id           UUID PRIMARY KEY,
    subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
    subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
    UNIQUE (subject_rank, subject)
);
CREATE TABLE vertebrate_diet_food (
    diet_id UUID        NOT NULL REFERENCES vertebrate_diet(id),
    food    VARCHAR(32) NOT NULL,                             -- VertebrateFood enum name
    PRIMARY KEY (diet_id, food)
);
CREATE TABLE vertebrate_activity (
    id           UUID PRIMARY KEY,
    subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
    subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
    UNIQUE (subject_rank, subject)
);
CREATE TABLE vertebrate_activity_time (
    activity_id UUID        NOT NULL REFERENCES vertebrate_activity(id),
    time_of_day VARCHAR(16) NOT NULL,                         -- ActivityTime enum name
    PRIMARY KEY (activity_id, time_of_day)
);
CREATE TABLE bird_nesting (
    id           UUID PRIMARY KEY,
    subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
    subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
    nest         VARCHAR(32),                                 -- NestType enum name
    chicks       VARCHAR(32),                                 -- ChickDevelopment enum name
    UNIQUE (subject_rank, subject),
    CONSTRAINT bird_nesting_something_recorded CHECK (nest IS NOT NULL OR chicks IS NOT NULL)
);
CREATE TABLE reptile_venom (
    id           UUID PRIMARY KEY,
    subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
    subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
    status       VARCHAR(16)   NOT NULL,                      -- VenomStatus enum name
    advice       VARCHAR(1000),
    UNIQUE (subject_rank, subject),
    CONSTRAINT reptile_venom_advice_when_dangerous CHECK (status <> 'DANGEROUS' OR advice IS NOT NULL)
);
CREATE TABLE reptile_birth (
    id           UUID PRIMARY KEY,
    subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
    subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
    mode         VARCHAR(16)   NOT NULL,                      -- BirthMode enum name
    UNIQUE (subject_rank, subject)
);

-- ── Sightings and photos ───────────────────────────────────────────────────────────────────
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

-- ── Cross-domain catalog search: token view + trigram indexes ──────────────────────────────
CREATE OR REPLACE VIEW vertebrate_catalog_token AS
      SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'vertebrates' AS domain, 'vertebrate-order'   AS entity_type FROM vertebrate_order o
UNION ALL SELECT o.taxonomic_order, o.name, false, 'vertebrates', 'vertebrate-order'   FROM vertebrate_order o
UNION ALL SELECT cn.label, o.name, false, 'vertebrates', 'vertebrate-order'   FROM vertebrate_order_common_name  cn JOIN vertebrate_order  o ON cn.order_id  = o.id
UNION ALL SELECT f.name, f.name, true,  'vertebrates', 'vertebrate-family'  FROM vertebrate_family f
UNION ALL SELECT f.taxonomic_family, f.name, false, 'vertebrates', 'vertebrate-family'  FROM vertebrate_family f
UNION ALL SELECT cn.label, f.name, false, 'vertebrates', 'vertebrate-family'  FROM vertebrate_family_common_name cn JOIN vertebrate_family f ON cn.family_id = f.id
UNION ALL SELECT g.name, g.name, true,  'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus g
UNION ALL SELECT g.taxonomic_genus, g.name, false, 'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus g
UNION ALL SELECT cn.label, g.name, false, 'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus_common_name  cn JOIN vertebrate_genus  g ON cn.genus_id  = g.id
UNION ALL SELECT s.name, s.name, true,  'vertebrates', 'vertebrate-species' FROM vertebrate_species s
UNION ALL SELECT s.epithet, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s
UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s JOIN vertebrate_genus g ON s.genus_id = g.id
UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s JOIN vertebrate_genus g ON s.genus_id = g.id
UNION ALL SELECT cn.label, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species_common_name cn JOIN vertebrate_species s ON cn.species_id = s.id;

-- Operator class is schema-qualified (public.gin_trgm_ops) rather than relying on search_path:
-- the schema-drift IT applies this DDL with search_path restricted to an isolated scratch
-- schema, and pg_trgm (installed once, database-wide) lives in "public".
CREATE INDEX IF NOT EXISTS vertebrate_order_name_trgm   ON vertebrate_order   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_family_name_trgm  ON vertebrate_family  USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_genus_name_trgm   ON vertebrate_genus   USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_species_name_trgm ON vertebrate_species USING gin (lower(name) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_species_cn_trgm   ON vertebrate_species_common_name USING gin (lower(label) public.gin_trgm_ops);
-- The token view also searches each rank's scientific name, the species epithet, and every rank's
-- common-name labels, so those columns need their own trigram indexes too (search matches
-- `lower(token) LIKE '%q%'`, so each index is on `lower(<col>)`).
CREATE INDEX IF NOT EXISTS vertebrate_order_taxo_trgm    ON vertebrate_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_family_taxo_trgm   ON vertebrate_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_genus_taxo_trgm    ON vertebrate_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_species_epithet_trgm ON vertebrate_species USING gin (lower(epithet)        public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_order_cn_trgm      ON vertebrate_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_family_cn_trgm     ON vertebrate_family_common_name USING gin (lower(label) public.gin_trgm_ops);
CREATE INDEX IF NOT EXISTS vertebrate_genus_cn_trgm      ON vertebrate_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);
