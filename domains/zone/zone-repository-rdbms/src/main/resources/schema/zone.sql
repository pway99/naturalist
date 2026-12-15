-- Zone catalogue schema: the zones and their sub-zones. A sub-zone belongs to its zone (a real FK on the zone's numeric id, so a
-- sub-zone never outlives or precedes it). soil_profile_name is a soft cross-domain reference (soil owns
-- it, and the zone domain may not depend on soil), so it is a plain nullable column with NO FK. The pest
-- pressure history is a value-object list that is only ever read and written with its sub-zone, so it is
-- stored with it as a JSON array in a TEXT column.

DROP TABLE IF EXISTS zone_share;
DROP TABLE IF EXISTS sub_zone;
DROP TABLE IF EXISTS zone_info;

CREATE TABLE zone_info (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zone_id UUID        NOT NULL UNIQUE,
    title   VARCHAR(64) NOT NULL,
    type    VARCHAR(16) NOT NULL,
    owner_name VARCHAR(64) NOT NULL,
    sharing    VARCHAR(16) NOT NULL,
    CONSTRAINT zone_info_owner_title_key UNIQUE (owner_name, title)
);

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
