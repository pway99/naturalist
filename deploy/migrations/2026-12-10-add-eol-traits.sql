-- One-off: add the EOL traits (TraitBank) to a database db-init built before them (2026-12-10). Runbook:
-- docs/runbooks/local-stack.md, "Adding the EOL traits (one-off)".
--
-- It creates schema eol_traits with its empty tables and their index, exactly as
-- external-authorities/eol/eol-repository-rdbms/src/main/resources/schema/eol-traits.sql defines them (without its
-- DROPs), so db-init's drift check passes afterwards. The EOL importer fills the tables.
--
-- One transaction: it creates everything or nothing. It is idempotent (IF NOT EXISTS), never drops or alters
-- anything, and touches no other schema. Names are schema-qualified, so the search_path does not matter. Tested by
-- AddEolTraitsMigrationIT.

BEGIN;

CREATE SCHEMA IF NOT EXISTS eol_traits;

CREATE TABLE IF NOT EXISTS eol_traits.resource (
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

CREATE TABLE IF NOT EXISTS eol_traits.term (
    id    INT          GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug  VARCHAR(24)  NOT NULL UNIQUE,                         -- t- and 20 hex of the URI's SHA-256
    uri   VARCHAR(512) NOT NULL UNIQUE,
    label TEXT,
    kind  VARCHAR(16)                                           -- MEASUREMENT, ASSOCIATION, VALUE, METADATA
);

CREATE TABLE IF NOT EXISTS eol_traits.term_parent (
    term_id   INT NOT NULL REFERENCES eol_traits.term (id),
    parent_id INT NOT NULL REFERENCES eol_traits.term (id),
    PRIMARY KEY (term_id, parent_id)
);

CREATE TABLE IF NOT EXISTS eol_traits.source (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- the source's own link, usually a URL
);

CREATE TABLE IF NOT EXISTS eol_traits.citation (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS eol_traits.remark (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS eol_traits.method (
    id   SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT     NOT NULL
);

CREATE TABLE IF NOT EXISTS eol_traits.subject_name (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- the source's scientific name, HTML stripped
);

CREATE TABLE IF NOT EXISTS eol_traits.literal (
    id   INT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text TEXT NOT NULL                                          -- free-text values, only where the value is text
);

-- value_kind: T a term (value_term_id), M a measurement (measurement verbatim, units_id, normal_measurement,
-- normal_units_id), L free text (literal_id), P another EOL page (object_page_id).
CREATE TABLE IF NOT EXISTS eol_traits.trait (
    id                    BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trait_pk              VARCHAR(32) NOT NULL UNIQUE,          -- the slug, e.g. r573-pk211621440 or 32 hex
    page_id               BIGINT      NOT NULL,
    resource_id           INT         NOT NULL REFERENCES eol_traits.resource (id),
    predicate_id          INT         NOT NULL REFERENCES eol_traits.term (id),
    value_kind            CHAR(1)     NOT NULL CHECK (value_kind IN ('T', 'M', 'L', 'P')),
    value_term_id         INT         REFERENCES eol_traits.term (id),
    object_page_id        BIGINT,
    literal_id            INT         REFERENCES eol_traits.literal (id),
    measurement           TEXT,
    units_id              INT         REFERENCES eol_traits.term (id),
    normal_measurement    NUMERIC,
    normal_units_id       INT         REFERENCES eol_traits.term (id),
    subject_name_id       INT         REFERENCES eol_traits.subject_name (id),
    source_id             INT         REFERENCES eol_traits.source (id),
    citation_id           INT         REFERENCES eol_traits.citation (id),
    remark_id             INT         REFERENCES eol_traits.remark (id),
    method_id             SMALLINT    REFERENCES eol_traits.method (id),
    sample_size           TEXT,
    sex_id                INT         REFERENCES eol_traits.term (id),
    life_stage_id         INT         REFERENCES eol_traits.term (id),
    statistical_method_id INT         REFERENCES eol_traits.term (id)
);

CREATE INDEX IF NOT EXISTS trait_page_predicate ON eol_traits.trait (page_id, predicate_id);

-- role: C compiler, N contributor, D determined by.
CREATE TABLE IF NOT EXISTS eol_traits.trait_person (
    trait_id BIGINT  NOT NULL REFERENCES eol_traits.trait (id),
    role     CHAR(1) NOT NULL CHECK (role IN ('C', 'N', 'D')),
    term_id  INT     NOT NULL REFERENCES eol_traits.term (id),
    PRIMARY KEY (trait_id, role, term_id)
);

CREATE TABLE IF NOT EXISTS eol_traits.metadata (
    id                 INT         GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    metadata_pk        VARCHAR(40) NOT NULL UNIQUE,             -- the slug, e.g. reference-145775814
    predicate_id       INT         NOT NULL REFERENCES eol_traits.term (id),
    value_kind         CHAR(1)     NOT NULL CHECK (value_kind IN ('T', 'M', 'L')),
    value_term_id      INT         REFERENCES eol_traits.term (id),
    literal_id         INT         REFERENCES eol_traits.literal (id),
    measurement        TEXT,
    units_id           INT         REFERENCES eol_traits.term (id),
    normal_measurement NUMERIC,
    normal_units_id    INT         REFERENCES eol_traits.term (id)
);

-- ordinal keeps the order the record lists its metadata in.
CREATE TABLE IF NOT EXISTS eol_traits.trait_metadata (
    trait_id    BIGINT   NOT NULL REFERENCES eol_traits.trait (id),
    metadata_id INT      NOT NULL REFERENCES eol_traits.metadata (id),
    ordinal     SMALLINT NOT NULL,
    PRIMARY KEY (trait_id, metadata_id)
);

CREATE TABLE IF NOT EXISTS eol_traits.inferred (
    page_id  BIGINT NOT NULL,
    trait_id BIGINT NOT NULL REFERENCES eol_traits.trait (id),
    PRIMARY KEY (page_id, trait_id)
);

CREATE TABLE IF NOT EXISTS eol_traits.release (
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

COMMIT;
