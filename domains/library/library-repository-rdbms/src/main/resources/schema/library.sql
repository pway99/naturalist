DROP TABLE IF EXISTS reference_site;
DROP TABLE IF EXISTS citation_association;
DROP TABLE IF EXISTS citation;
DROP TABLE IF EXISTS glossary_term;
DROP TABLE IF EXISTS concept;

CREATE TABLE concept (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                    VARCHAR(64) NOT NULL UNIQUE,
    title                   TEXT        NOT NULL,
    description_preschool   TEXT        NOT NULL,
    description_elementary  TEXT        NOT NULL,
    description_secondary   TEXT        NOT NULL,
    description_university   TEXT       NOT NULL
);

CREATE TABLE glossary_term (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(64)  NOT NULL UNIQUE,
    term       VARCHAR(128) NOT NULL,
    definition TEXT         NOT NULL,
    example    TEXT
);

CREATE TABLE citation (
    id                            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                          VARCHAR(200) NOT NULL UNIQUE,
    kind                          VARCHAR(32)  NOT NULL,
    title                         TEXT         NOT NULL,
    author                        TEXT,
    year                          INTEGER,
    last_modified                 TIMESTAMPTZ,
    authority_source_id           VARCHAR(64)  NOT NULL,
    authority_source_display_name VARCHAR(128) NOT NULL,
    authority_url                 TEXT         NOT NULL
);

CREATE TABLE citation_association (
    id             UUID PRIMARY KEY,
    citation_id    BIGINT       NOT NULL REFERENCES citation(id),
    subject_domain VARCHAR(64)  NOT NULL,
    subject_rank   VARCHAR(32)  NOT NULL,
    subject_name   VARCHAR(128) NOT NULL,
    note           TEXT,
    -- one association per citation and subject, as CitationAssociationTestEntitySource's citationName+subject. One
    -- name at two ranks (the genus citrus, the species citrus) is two subjects
    CONSTRAINT citation_association_citation_subject
        UNIQUE (citation_id, subject_domain, subject_rank, subject_name)
);

-- The sites a model's suggested reference page may point to, kept by the administrator at /admin/reference-sites.
CREATE TABLE reference_site (
    id   UUID PRIMARY KEY,
    host VARCHAR(253) NOT NULL,
    -- one site per host, as ReferenceSiteTestEntitySource's host
    CONSTRAINT reference_site_host UNIQUE (host)
);
