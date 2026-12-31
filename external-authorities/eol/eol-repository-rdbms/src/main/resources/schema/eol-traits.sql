-- EOL TraitBank schema. Table names are unqualified: the file is applied with search_path set to the target
-- Postgres schema (eol_traits, and the importer builds eol_traits_next from the same file), so a release can be
-- swapped as a unit. Shaped for storage and query speed (design approach L): the large tables (trait, inferred,
-- trait_metadata) hold only fixed-width columns and numeric references, and every text that repeats lives in a
-- table of its own. The text tables carry no unique index on the text: the importer de-duplicates while it
-- stages, and nothing looks a text up by value. page_id is not a foreign key to eol_hierarchy: the two release
-- independently, and some pages are missing from the hierarchy.

DROP TABLE IF EXISTS release CASCADE;
DROP TABLE IF EXISTS inferred CASCADE;
DROP TABLE IF EXISTS trait_metadata CASCADE;
DROP TABLE IF EXISTS metadata CASCADE;
DROP TABLE IF EXISTS trait_person CASCADE;
DROP TABLE IF EXISTS trait CASCADE;
DROP TABLE IF EXISTS literal CASCADE;
DROP TABLE IF EXISTS subject_name CASCADE;
DROP TABLE IF EXISTS method CASCADE;
DROP TABLE IF EXISTS remark CASCADE;
DROP TABLE IF EXISTS citation CASCADE;
DROP TABLE IF EXISTS source CASCADE;
DROP TABLE IF EXISTS term_parent CASCADE;
DROP TABLE IF EXISTS term CASCADE;
DROP TABLE IF EXISTS resource CASCADE;

CREATE TABLE resource (
    id             INT          PRIMARY KEY,                    -- EOL's own resource id
    slug           VARCHAR(24)  NOT NULL UNIQUE,                -- e.g. resource-499
    title          TEXT         NOT NULL,
    partner        TEXT,
    partner_home   TEXT,
    description    TEXT,
    repository_id  INT,
    zenodo_record  VARCHAR(16),
    licence        VARCHAR(32)  NOT NULL,                       -- SPDX-style id, e.g. cc-by-4.0
    licence_origin VARCHAR(8)   NOT NULL                        -- ZENODO, CURATED or NONE
);

CREATE TABLE term (
    id    INT          GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug  VARCHAR(24)  NOT NULL UNIQUE,                         -- t- and 20 hex of the URI's SHA-256
    uri   VARCHAR(512) NOT NULL UNIQUE,
    label TEXT,
    kind  VARCHAR(16)                                           -- MEASUREMENT, ASSOCIATION, VALUE, METADATA
);

CREATE TABLE term_parent (
    term_id   INT NOT NULL REFERENCES term (id),
    parent_id INT NOT NULL REFERENCES term (id),
    PRIMARY KEY (term_id, parent_id)
);

CREATE TABLE source (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- the source's own link, usually a URL
);

CREATE TABLE citation (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL
);

CREATE TABLE remark (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL
);

CREATE TABLE method (
    id   SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT     NOT NULL
);

CREATE TABLE subject_name (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- the source's scientific name, HTML stripped
);

CREATE TABLE literal (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- free-text values, only where the value is text
);

-- value_kind: T a term (value_term_id), M a measurement (measurement verbatim, units_id, normal_measurement,
-- normal_units_id), L free text (literal_id), P another EOL page (object_page_id).
CREATE TABLE trait (
    id                    BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trait_pk              VARCHAR(32) NOT NULL UNIQUE,          -- the slug, e.g. r573-pk211621440 or 32 hex
    page_id               BIGINT      NOT NULL,
    resource_id           INT         NOT NULL REFERENCES resource (id),
    predicate_id          INT         NOT NULL REFERENCES term (id),
    value_kind            CHAR(1)     NOT NULL CHECK (value_kind IN ('T', 'M', 'L', 'P')),
    value_term_id         INT         REFERENCES term (id),
    object_page_id        BIGINT,
    literal_id            INT         REFERENCES literal (id),
    measurement           TEXT,
    units_id              INT         REFERENCES term (id),
    normal_measurement    NUMERIC,
    normal_units_id       INT         REFERENCES term (id),
    subject_name_id       INT         REFERENCES subject_name (id),
    source_id             INT         REFERENCES source (id),
    citation_id           INT         REFERENCES citation (id),
    remark_id             INT         REFERENCES remark (id),
    method_id             SMALLINT    REFERENCES method (id),
    sample_size           TEXT,
    sex_id                INT         REFERENCES term (id),
    life_stage_id         INT         REFERENCES term (id),
    statistical_method_id INT         REFERENCES term (id)
);

CREATE INDEX trait_page_predicate ON trait (page_id, predicate_id);

-- The records that name a page as their value: who eats it, who visits it.
CREATE INDEX trait_object_page ON trait (object_page_id, predicate_id) WHERE object_page_id IS NOT NULL;

-- role: C compiler, N contributor, D determined by.
CREATE TABLE trait_person (
    trait_id BIGINT  NOT NULL REFERENCES trait (id),
    role     CHAR(1) NOT NULL CHECK (role IN ('C', 'N', 'D')),
    term_id  INT     NOT NULL REFERENCES term (id),
    PRIMARY KEY (trait_id, role, term_id)
);

CREATE TABLE metadata (
    id                 INT         GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    metadata_pk        VARCHAR(40) NOT NULL UNIQUE,             -- the slug, e.g. reference-145775814
    predicate_id       INT         NOT NULL REFERENCES term (id),
    value_kind         CHAR(1)     NOT NULL CHECK (value_kind IN ('T', 'M', 'L')),
    value_term_id      INT         REFERENCES term (id),
    literal_id         INT         REFERENCES literal (id),
    measurement        TEXT,
    units_id           INT         REFERENCES term (id),
    normal_measurement NUMERIC,
    normal_units_id    INT         REFERENCES term (id)
);

-- ordinal keeps the order the record lists its metadata in.
CREATE TABLE trait_metadata (
    trait_id    BIGINT   NOT NULL REFERENCES trait (id),
    metadata_id INT      NOT NULL REFERENCES metadata (id),
    ordinal     SMALLINT NOT NULL,
    PRIMARY KEY (trait_id, metadata_id)
);

CREATE TABLE inferred (
    page_id  BIGINT NOT NULL,
    trait_id BIGINT NOT NULL REFERENCES trait (id),
    PRIMARY KEY (page_id, trait_id)
);

CREATE TABLE release (
    id             BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           VARCHAR(24) NOT NULL UNIQUE,                 -- e.g. traits-2026-06-26
    snapshot       DATE        NOT NULL,
    zenodo_record  VARCHAR(16) NOT NULL,
    archive_md5    VARCHAR(32) NOT NULL,
    licence        VARCHAR(32),                                 -- the release's own, e.g. cc-by-4.0
    imported_at    TIMESTAMPTZ NOT NULL,
    trait_count    BIGINT      NOT NULL,
    metadata_count BIGINT      NOT NULL,
    inferred_count BIGINT      NOT NULL,
    resource_count BIGINT      NOT NULL
);
