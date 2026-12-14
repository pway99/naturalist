-- One-off: add the zone catalogue to a database db-init built before it (2026-12-13, ecology log).
-- Runbook: docs/runbooks/local-stack.md, "Adding the zone catalogue (one-off)".
--
-- It creates the tables zone_info and sub_zone, empty, with the index on sub_zone, exactly as
-- domains/zone/zone-repository-rdbms/src/main/resources/schema/zone.sql defines them (without its DROPs), so
-- db-init's drift check passes afterwards. db-init loads no zone records (as it loads no garden or soil records),
-- so neither does this.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when either table already exists. It is one DO block, so it is one
-- statement and one transaction: it either adds everything or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that composes the zone catalogue.

DO $zones$
DECLARE
    existing TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('zone_info') IS NOT NULL THEN existing := existing || 'zone_info'::TEXT; END IF;
    IF to_regclass('sub_zone') IS NOT NULL THEN existing := existing || 'sub_zone'::TEXT; END IF;
    IF cardinality(existing) > 0 THEN
        RAISE EXCEPTION 'Refusing to add the zone catalogue: % already exist(s). Nothing was changed.',
            array_to_string(existing, ', ');
    END IF;

    CREATE TABLE zone_info (
        id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name VARCHAR(64) NOT NULL UNIQUE,
        type VARCHAR(16) NOT NULL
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

    RAISE NOTICE 'added the zone catalogue tables';
END
$zones$;
