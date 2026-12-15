-- One-off: give zones an owner and a sharing level, in a database built with zone ids (2026-12-14-zone-ids.sql).
--
-- zone_info's title column is renamed name, the word the domain uses for it. zone_info gains owner_name (VARCHAR(64) NOT NULL) and sharing (VARCHAR(16) NOT NULL), and a name becomes unique per
-- owner. Every existing zone is given to patrick-way and shared with EVERYONE, as the fixtures hold the back yard and
-- Box 1. zone_share is created for the per-naturalist sharing the next step adds. The result matches
-- domains/zone/zone-repository-rdbms/src/main/resources/schema/zone.sql (without its DROPs), so db-init's drift check
-- passes afterwards. It is one transaction under psql --single-transaction, and it fails, changing nothing, if run twice.
-- It is not applied automatically; run it by hand against the hosted database before deploying the build that reads it.

ALTER TABLE zone_info
    ADD COLUMN owner_name VARCHAR(64) NOT NULL DEFAULT 'patrick-way',
    ADD COLUMN sharing VARCHAR(16) NOT NULL DEFAULT 'EVERYONE';

ALTER TABLE zone_info
    ALTER COLUMN owner_name DROP DEFAULT,
    ALTER COLUMN sharing DROP DEFAULT;

ALTER TABLE zone_info RENAME COLUMN title TO name;
-- A renamed column keeps its not-null constraint's old name; the drift check compares names.
ALTER TABLE zone_info RENAME CONSTRAINT zone_info_title_not_null TO zone_info_name_not_null;

CREATE UNIQUE INDEX zone_info_owner_name_key ON zone_info (owner_name, lower(name));

CREATE TABLE zone_share (
    zone_id         BIGINT      NOT NULL REFERENCES zone_info (id),
    naturalist_name VARCHAR(64) NOT NULL,
    UNIQUE (zone_id, naturalist_name)
);

CREATE TABLE zone_photo (
    id            UUID         PRIMARY KEY,
    zone_id       BIGINT       NOT NULL REFERENCES zone_info (id),
    taken_on      DATE         NOT NULL,
    date_added    TIMESTAMPTZ  NOT NULL,
    resource_name VARCHAR(255) NOT NULL
);

CREATE INDEX zone_photo_zone_idx ON zone_photo (zone_id);
