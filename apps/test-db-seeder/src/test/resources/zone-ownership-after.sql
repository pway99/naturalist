-- The zone schema as it stood once deploy/migrations/2026-12-15-zone-ownership.sql had run: schema/zone.sql as of
-- 0781b605, the commit before the zone photos moved to the photo store. A frozen copy (ZoneOwnershipMigrationIT), so
-- later changes to schema/zone.sql do not change what the one-off script is checked against. A later column is checked
-- by its own migration (2026-12-16-journal-zone-photo-ids.sql moved zone_photo to photo_id).

-- Zone catalogue schema: the zones and their sub-zones. A sub-zone belongs to its zone (a real FK on the zone's numeric id, so a
-- sub-zone never outlives or precedes it). soil_profile_name is a soft cross-domain reference (soil owns
-- it, and the zone domain may not depend on soil), so it is a plain nullable column with NO FK. The pest
-- pressure history is a value-object list that is only ever read and written with its sub-zone, so it is
-- stored with it as a JSON array in a TEXT column.

DROP TABLE IF EXISTS zone_photo;
DROP TABLE IF EXISTS zone_share;
DROP TABLE IF EXISTS sub_zone;
DROP TABLE IF EXISTS zone_info;

CREATE TABLE zone_info (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zone_id UUID        NOT NULL UNIQUE,
    name   VARCHAR(64) NOT NULL,
    type    VARCHAR(16) NOT NULL,
    owner_name VARCHAR(64) NOT NULL,
    sharing    VARCHAR(16) NOT NULL
);

-- A name is unique per owner whatever its case: "Meadow" and "meadow" are one name.
CREATE UNIQUE INDEX zone_info_owner_name_key ON zone_info (owner_name, lower(name));

-- Who a zone is shared with by name, beyond its owner and EVERYONE. Step 2 of the zone ownership work reads it.
CREATE TABLE zone_share (
    zone_id         BIGINT      NOT NULL REFERENCES zone_info (id),
    naturalist_name VARCHAR(64) NOT NULL,
    UNIQUE (zone_id, naturalist_name)
);

CREATE TABLE sub_zone (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                  VARCHAR(64) NOT NULL UNIQUE,
    parent_zone_id        BIGINT      NOT NULL REFERENCES zone_info (id),
    position              VARCHAR(16) NOT NULL,
    area_sqft             NUMERIC     NOT NULL,
    surface_habitat_risk  VARCHAR(16) NOT NULL,
    soil_profile_name     VARCHAR(64),                  -- nullable soft ref to soil_profile_info.name, no FK
    pest_pressure_history TEXT        NOT NULL DEFAULT '[]'
);

CREATE INDEX sub_zone_parent_zone_id_idx ON sub_zone (parent_zone_id);

-- The dated photo gallery of a zone. The row is keyed by its own UUID, and the bytes live in the image store, in the zone
-- space, under resource_name. taken_on is the day the photo shows the zone, date_added when it was uploaded.
CREATE TABLE zone_photo (
    id            UUID         PRIMARY KEY,
    zone_id       BIGINT       NOT NULL REFERENCES zone_info (id),
    taken_on      DATE         NOT NULL,
    date_added    TIMESTAMPTZ  NOT NULL,
    resource_name VARCHAR(255) NOT NULL
);

CREATE INDEX zone_photo_zone_idx ON zone_photo (zone_id);
