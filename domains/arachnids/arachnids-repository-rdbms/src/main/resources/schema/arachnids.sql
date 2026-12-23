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
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX arachnid_order_eol_page_id_uq ON arachnid_order (eol_page_id);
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
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX arachnid_family_eol_page_id_uq ON arachnid_family (eol_page_id);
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
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX arachnid_genus_eol_page_id_uq ON arachnid_genus (eol_page_id);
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
    description_university  TEXT NOT NULL,
    eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
);
CREATE UNIQUE INDEX arachnid_species_eol_page_id_uq ON arachnid_species (eol_page_id);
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
UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id
UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id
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
