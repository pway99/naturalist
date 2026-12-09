-- Clades domain schema. A clade's placement points at EOL page ids and its references at library citation
-- names: both are other systems' keys, so they are plain columns with NO FK. Only the child tables carry a real
-- numeric FK, to their clade.
--
-- placement_kind ON_EOL: eol_node is the bookmarked EOL node, and the clade has no lower boundary rows.
-- placement_kind BETWEEN_RUNGS: eol_node is the upper boundary, and clade_lower_boundary holds the lower set.

DROP TABLE IF EXISTS clade_reference CASCADE;
DROP TABLE IF EXISTS clade_lower_boundary CASCADE;
DROP TABLE IF EXISTS clade CASCADE;

CREATE TABLE clade (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                   VARCHAR(64)  NOT NULL UNIQUE,
    display_name           VARCHAR(128) NOT NULL,
    placement_kind         VARCHAR(16)  NOT NULL CHECK (placement_kind IN ('ON_EOL', 'BETWEEN_RUNGS')),
    eol_node               VARCHAR(32)  NOT NULL,            -- EOL page id, no FK
    description_preschool  TEXT NOT NULL,
    description_elementary TEXT NOT NULL,
    description_secondary  TEXT NOT NULL,
    description_university TEXT NOT NULL
);
CREATE INDEX clade_eol_node_idx ON clade (eol_node);
-- One bookmark per EOL node (the command's uniqueBookmark rule), held here too so two concurrent saves cannot both
-- pass the command's check. A between-rungs clade's eol_node is its upper boundary, which many clades may share.
CREATE UNIQUE INDEX clade_bookmark_eol_node_uq ON clade (eol_node) WHERE placement_kind = 'ON_EOL';

CREATE TABLE clade_lower_boundary (
    clade_id BIGINT      NOT NULL REFERENCES clade(id),
    eol_node VARCHAR(32) NOT NULL,                           -- EOL page id, no FK
    PRIMARY KEY (clade_id, eol_node)
);
CREATE INDEX clade_lower_boundary_eol_node_idx ON clade_lower_boundary (eol_node);

-- The CladeReference entity: its own UUIDv7 key, one row per citation recognising a clade.
CREATE TABLE clade_reference (
    id            UUID         PRIMARY KEY,
    clade_id      BIGINT       NOT NULL REFERENCES clade(id),
    citation_name VARCHAR(200) NOT NULL,                     -- library citation slug, no FK
    UNIQUE (clade_id, citation_name)
);
