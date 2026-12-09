-- EOL Dynamic Hierarchy schema. Table names are unqualified: the file is applied with search_path set to the
-- target Postgres schema (eol_hierarchy, and the importer builds eol_hierarchy_next from the same file), so a
-- release can be swapped as a unit. The parent chain is a real numeric FK. higherClassification is not
-- stored, because the chain holds the same information.

DROP TABLE IF EXISTS synonym CASCADE;
DROP TABLE IF EXISTS taxon CASCADE;
DROP TABLE IF EXISTS release CASCADE;

CREATE TABLE taxon (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    taxon_id            VARCHAR(16) NOT NULL UNIQUE,           -- the slug, e.g. eol-000001071526
    parent_id           BIGINT REFERENCES taxon (id),          -- null for the root, Life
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

CREATE INDEX taxon_parent_id ON taxon (parent_id);
CREATE INDEX taxon_match_key ON taxon (match_key);
CREATE UNIQUE INDEX taxon_page_id ON taxon (page_id) WHERE page_id IS NOT NULL;

CREATE TABLE synonym (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    synonym_id          VARCHAR(16) NOT NULL UNIQUE,           -- the slug, e.g. syn-000000000001
    accepted_id         BIGINT      NOT NULL REFERENCES taxon (id),
    scientific_name     TEXT        NOT NULL,
    canonical_name      TEXT        NOT NULL,
    authorship          TEXT,
    rank                VARCHAR(32),
    dataset_id          TEXT        NOT NULL,
    source              TEXT        NOT NULL,
    further_information TEXT,
    match_key           TEXT        NOT NULL
);

CREATE INDEX synonym_accepted_id ON synonym (accepted_id);
CREATE INDEX synonym_match_key ON synonym (match_key);

CREATE TABLE release (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(16)  NOT NULL UNIQUE,
    version       TEXT         NOT NULL,
    zenodo_record TEXT         NOT NULL,
    archive_md5   VARCHAR(32)  NOT NULL,
    imported_at   TIMESTAMPTZ  NOT NULL,
    taxon_count   BIGINT       NOT NULL,
    synonym_count BIGINT       NOT NULL
);
