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
DROP TABLE IF EXISTS pending_identification;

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
CREATE INDEX sighting_naturalist_zone_idx ON sighting (observed_by, zone_id);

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
    photo_id      UUID         NOT NULL,                            -- soft ref to photo.id (photos domain), no FK
    -- the photo's share (PhotoShare): all null while the photo is private
    share_subject_domain VARCHAR(64),                                -- the organism it is shared for, stored flat
    share_subject_rank   VARCHAR(32),
    share_subject_name   VARCHAR(128),
    share_status         VARCHAR(16),                                -- SUBMITTED | SHARED | RETURNED
    share_submitted_on   TIMESTAMPTZ,
    share_reviewed_on    TIMESTAMPTZ,
    share_note           TEXT                                        -- the reviewer's note, set when RETURNED
);
CREATE INDEX sighting_photo_sighting_idx ON sighting_photo (sighting_id);
-- the review queue: the photos with one share status, oldest submitted first
CREATE INDEX sighting_photo_share_status_idx ON sighting_photo (share_status, share_submitted_on);

CREATE TABLE sighting_photo_subject (
    photo_id       UUID         NOT NULL REFERENCES sighting_photo (id),   -- no cascade: tags go first
    ordinal        INTEGER      NOT NULL,                                  -- read back in order
    subject_domain VARCHAR(64)  NOT NULL,
    subject_rank   VARCHAR(32)  NOT NULL,
    subject_name   VARCHAR(128) NOT NULL,
    PRIMARY KEY (photo_id, ordinal),
    UNIQUE (photo_id, subject_domain, subject_rank, subject_name)
);

-- A stakeout watches an organism (the whole target) or a zone (no target, and a zone_id). Its finds are visitors to the
-- organism (kind and count) or things spotted in the zone (a name, the naturalist's words, or both). That a find's shape
-- matches its stakeout's target is the aggregate's rule, not the database's.
CREATE TABLE stakeout (
    id               UUID PRIMARY KEY,
    observed_by      VARCHAR(128) NOT NULL,                     -- naturalist slug, no FK
    target_domain    VARCHAR(64),                               -- the target group is null together for a zone
    target_rank      VARCHAR(32),
    target_name      VARCHAR(128),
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
    CONSTRAINT stakeout_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL),
    CONSTRAINT stakeout_target_or_zone CHECK (
        (target_domain IS NOT NULL AND target_rank IS NOT NULL AND target_name IS NOT NULL)
        OR (target_domain IS NULL AND target_rank IS NULL AND target_name IS NULL
            AND target_count IS NULL AND target_stage IS NULL AND zone_id IS NOT NULL))
);
CREATE INDEX stakeout_observed_by_idx ON stakeout (observed_by, started_on DESC);
CREATE INDEX stakeout_target_idx ON stakeout (target_domain, target_rank, target_name);

CREATE TABLE stakeout_find (
    id             UUID PRIMARY KEY,
    stakeout_id    UUID         NOT NULL REFERENCES stakeout (id),   -- no cascade: the finds go first
    subject_domain VARCHAR(64),                                      -- null together for something in words only
    subject_rank   VARCHAR(32),
    subject_name   VARCHAR(128),
    kind           VARCHAR(32),                                      -- set for a visitor, null for something spotted
    count          INTEGER,
    words          VARCHAR(200),                                     -- the naturalist's own description
    looked_where   VARCHAR(16),                                      -- LookedWhere constant name
    CONSTRAINT stakeout_find_visitor_or_spotted CHECK (
        (kind IS NOT NULL AND count IS NOT NULL AND words IS NULL AND looked_where IS NULL
            AND subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
        OR (kind IS NULL AND (
            (subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
            OR (subject_domain IS NULL AND subject_rank IS NULL AND subject_name IS NULL AND words IS NOT NULL))))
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

-- A naturalist's request to identify one photo, settled later by a background worker (2026-12-17). Its own table with no
-- foreign key: the naturalist, the zone, the sub-zone and every participant reference belong to other domains, and
-- correcting is a soft reference to a sighting that may be gone by the time the worker looks. The form's participants
-- and interactions are stored as they were submitted, each as one jsonb array of flat domain / rank / name rows
-- (rebuilt through the participant codec), and the model's answer, for a not-kept request, as one jsonb object: none is
-- ever queried into. The worker claims a request by setting attempted_at in one UPDATE, and a claim older than a stale
-- bound is up for grabs again.
CREATE TABLE pending_identification (
    id                UUID PRIMARY KEY,
    naturalist        VARCHAR(128) NOT NULL,                -- naturalist slug, no FK
    searched          JSONB        NOT NULL,                -- the form's participants, an array
    interactions      JSONB        NOT NULL,                -- the form's interactions, an array
    observed_on       TIMESTAMPTZ  NOT NULL,
    zone_id           UUID,                                 -- soft ref to zone_info.zone_id, no FK
    sub_zone_name     VARCHAR(64),                          -- soft ref to sub_zone.name, no FK
    area_lat          INTEGER,                              -- GridCell latIndex, null together with area_lon
    area_lon          INTEGER,
    notes             TEXT,
    target            TEXT         NOT NULL,
    count             INTEGER,
    stage             VARCHAR(40),
    location          TEXT,
    correcting        UUID,                                 -- soft ref to sighting.id, no FK
    photo             VARCHAR(255),                         -- the stored photo's file name, null once deleted
    status            VARCHAR(16)  NOT NULL,                -- WAITING, NOT_KEPT or FAILED
    submitted_at      TIMESTAMPTZ  NOT NULL,
    attempted_at      TIMESTAMPTZ,                          -- the worker's claim, null until one has claimed it
    answer            JSONB,                                -- present exactly when NOT_KEPT
    failure_reason    VARCHAR(32),                          -- the failure group is present exactly when FAILED
    failure_limit     TEXT,
    failure_reset_at  TIMESTAMPTZ,
    CONSTRAINT pending_identification_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
    CONSTRAINT pending_identification_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL),
    CONSTRAINT pending_identification_status CHECK (status IN ('WAITING', 'NOT_KEPT', 'FAILED')),
    CONSTRAINT pending_identification_answer_iff_not_kept CHECK ((answer IS NOT NULL) = (status = 'NOT_KEPT')),
    CONSTRAINT pending_identification_failure_iff_failed CHECK ((failure_reason IS NOT NULL) = (status = 'FAILED'))
);
CREATE INDEX pending_identification_naturalist_idx ON pending_identification (naturalist, submitted_at DESC);
CREATE INDEX pending_identification_status_idx ON pending_identification (status, submitted_at);
