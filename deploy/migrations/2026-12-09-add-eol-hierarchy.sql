-- One-off: add the EOL hierarchy to a database db-init built before it (2026-12-09). Runbook:
-- docs/runbooks/local-stack.md, "Adding the EOL hierarchy (one-off)".
--
-- It creates schema eol_hierarchy with the empty tables taxon, synonym and release and their indexes, exactly as
-- external-authorities/eol/eol-repository-rdbms/src/main/resources/schema/eol.sql defines them (without its DROPs),
-- so db-init's drift check passes afterwards. The EOL importer fills the tables.
--
-- One transaction: it creates everything or nothing. It is idempotent (IF NOT EXISTS), never drops or alters
-- anything, and touches no other schema. Names are schema-qualified, so the search_path does not matter.

BEGIN;

CREATE SCHEMA IF NOT EXISTS eol_hierarchy;

CREATE TABLE IF NOT EXISTS eol_hierarchy.taxon (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    taxon_id            VARCHAR(16) NOT NULL UNIQUE,           -- the slug, e.g. eol-000001071526
    parent_id           BIGINT REFERENCES eol_hierarchy.taxon (id),          -- null for the root, Life
    scientific_name     TEXT        NOT NULL,
    canonical_name      TEXT        NOT NULL,
    authorship          TEXT,
    rank                VARCHAR(32),
    page_id             BIGINT,
    landmark            SMALLINT,
    dataset_id          TEXT        NOT NULL,
    source              TEXT        NOT NULL,
    further_information TEXT,
    match_key           TEXT        NOT NULL
);

CREATE INDEX IF NOT EXISTS taxon_parent_id ON eol_hierarchy.taxon (parent_id);
CREATE INDEX IF NOT EXISTS taxon_match_key ON eol_hierarchy.taxon (match_key);
CREATE UNIQUE INDEX IF NOT EXISTS taxon_page_id ON eol_hierarchy.taxon (page_id) WHERE page_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS eol_hierarchy.synonym (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    synonym_id          VARCHAR(16) NOT NULL UNIQUE,           -- the slug, e.g. syn-000000000001
    accepted_id         BIGINT      NOT NULL REFERENCES eol_hierarchy.taxon (id),
    scientific_name     TEXT        NOT NULL,
    canonical_name      TEXT        NOT NULL,
    authorship          TEXT,
    rank                VARCHAR(32),
    dataset_id          TEXT        NOT NULL,
    source              TEXT        NOT NULL,
    further_information TEXT,
    match_key           TEXT        NOT NULL
);

CREATE INDEX IF NOT EXISTS synonym_accepted_id ON eol_hierarchy.synonym (accepted_id);
CREATE INDEX IF NOT EXISTS synonym_match_key ON eol_hierarchy.synonym (match_key);

CREATE TABLE IF NOT EXISTS eol_hierarchy.release (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(16)  NOT NULL UNIQUE,
    version       TEXT         NOT NULL,
    zenodo_record TEXT         NOT NULL,
    archive_md5   VARCHAR(32)  NOT NULL,
    imported_at   TIMESTAMPTZ  NOT NULL,
    taxon_count   BIGINT       NOT NULL,
    synonym_count BIGINT       NOT NULL
);

COMMIT;
