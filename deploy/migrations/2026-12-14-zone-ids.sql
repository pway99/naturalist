-- One-off: key zones by a UUIDv7 zone_id and give them a title, in a database built before that (2026-12-14, zone ids).
-- Runbook: docs/runbooks/local-stack.md, "Giving zones ids (one-off)".
--
-- zone_info gains zone_id (UUID NOT NULL UNIQUE) and title (VARCHAR(64) NOT NULL) and loses name. The zone's name
-- becomes its title: backyard -> Backyard, box-1 -> Box 1, any other: hyphens to spaces, first letter capitalised.
-- backyard and box-1 take the fixed ids the fixtures and the Docker stack share; any other zone gets a fresh UUIDv7.
-- In sighting, stakeout, planting, soil_profile_info, sensor and sensor_reading, zone_name (VARCHAR(64)) becomes zone_id
-- (UUID, same nullability), filled by joining on the old name; their indexes and *_sub_zone_has_zone checks on it are
-- recreated under the names the schema files give them. The result matches
-- domains/{zone,ecology,garden,soil,sensors}/*-repository-rdbms/src/main/resources/schema/*.sql (without their DROPs),
-- so db-init's drift check passes afterwards.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when zone_info.zone_id already exists, when one of the seven tables is
-- missing, or when a zone_name in one of the six other tables names no zone_info.name. It is one DO block, so it is one
-- statement and one transaction: it either changes everything or nothing, with or without psql's --single-transaction.
-- It is not applied automatically; run it by hand against the hosted database before deploying the build that keys
-- zones by id.

DO $zoneids$
DECLARE
    required TEXT[] := ARRAY['zone_info', 'sighting', 'stakeout', 'planting', 'soil_profile_info', 'sensor', 'sensor_reading'];
    absent   TEXT[] := ARRAY[]::TEXT[];
    unknown  TEXT[] := ARRAY[]::TEXT[];
    tbl      TEXT;
    names    TEXT;
    zones    BIGINT;
BEGIN
    FOREACH tbl IN ARRAY required LOOP
        IF to_regclass(tbl) IS NULL THEN absent := absent || tbl; END IF;
    END LOOP;
    IF cardinality(absent) > 0 THEN
        RAISE EXCEPTION 'Refusing to give zones ids: table(s) % do not exist. Nothing was changed.',
            array_to_string(absent, ', ');
    END IF;

    IF EXISTS (SELECT 1 FROM pg_attribute
               WHERE attrelid = to_regclass('zone_info') AND attname = 'zone_id' AND NOT attisdropped) THEN
        RAISE EXCEPTION 'Refusing to give zones ids: zone_info.zone_id already exists. Nothing was changed.';
    END IF;

    FOREACH tbl IN ARRAY ARRAY['sighting', 'stakeout', 'planting', 'soil_profile_info', 'sensor', 'sensor_reading'] LOOP
        EXECUTE format('SELECT string_agg(DISTINCT quote_literal(t.zone_name), '', '') FROM %I t'
                       ' WHERE t.zone_name IS NOT NULL AND NOT EXISTS (SELECT 1 FROM zone_info z WHERE z.name = t.zone_name)',
                       tbl) INTO names;
        IF names IS NOT NULL THEN unknown := unknown || (tbl || ': ' || names); END IF;
    END LOOP;
    IF cardinality(unknown) > 0 THEN
        RAISE EXCEPTION 'Refusing to give zones ids: zone names that name no zone_info.name: %. Nothing was changed.',
            array_to_string(unknown, '; ');
    END IF;

    -- zone_info
    ALTER TABLE zone_info ADD COLUMN zone_id UUID, ADD COLUMN title VARCHAR(64);
    UPDATE zone_info SET
        zone_id = CASE name
            WHEN 'backyard' THEN '019b1beb-d900-7886-8348-4914a9e51501'::uuid
            WHEN 'box-1' THEN '019b1beb-d901-7ad3-b8dc-75b4353ceaf1'::uuid
            ELSE encode(set_bit(set_bit(overlay(uuid_send(gen_random_uuid())
                placing substring(int8send(floor(extract(epoch FROM clock_timestamp()) * 1000)::bigint) FROM 3)
                FROM 1 FOR 6), 52, 1), 53, 1), 'hex')::uuid
        END,
        title = CASE name
            WHEN 'backyard' THEN 'Backyard'
            WHEN 'box-1' THEN 'Box 1'
            ELSE upper(left(replace(name, '-', ' '), 1)) || substr(replace(name, '-', ' '), 2)
        END;
    GET DIAGNOSTICS zones = ROW_COUNT;
    ALTER TABLE zone_info ALTER COLUMN zone_id SET NOT NULL, ALTER COLUMN title SET NOT NULL,
        ADD UNIQUE (zone_id);

    -- every other table: zone_id filled by the old name, found through zone_info.name, which is still there
    ALTER TABLE sighting ADD COLUMN zone_id UUID;
    UPDATE sighting t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE sighting DROP COLUMN zone_name;
    ALTER TABLE sighting ADD CONSTRAINT sighting_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL);

    ALTER TABLE stakeout ADD COLUMN zone_id UUID;
    UPDATE stakeout t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE stakeout DROP COLUMN zone_name;
    ALTER TABLE stakeout ADD CONSTRAINT stakeout_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL);

    ALTER TABLE planting ADD COLUMN zone_id UUID;
    UPDATE planting t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE planting ALTER COLUMN zone_id SET NOT NULL, DROP COLUMN zone_name;

    ALTER TABLE soil_profile_info ADD COLUMN zone_id UUID;
    UPDATE soil_profile_info t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE soil_profile_info ALTER COLUMN zone_id SET NOT NULL, DROP COLUMN zone_name;

    ALTER TABLE sensor ADD COLUMN zone_id UUID;
    UPDATE sensor t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE sensor ALTER COLUMN zone_id SET NOT NULL, DROP COLUMN zone_name;
    CREATE INDEX sensor_zone_id_idx ON sensor (zone_id);

    ALTER TABLE sensor_reading ADD COLUMN zone_id UUID;
    UPDATE sensor_reading t SET zone_id = z.zone_id FROM zone_info z WHERE z.name = t.zone_name;
    ALTER TABLE sensor_reading ALTER COLUMN zone_id SET NOT NULL, DROP COLUMN zone_name;
    CREATE INDEX sensor_reading_zone_id_recorded_at_idx ON sensor_reading (zone_id, recorded_at);

    ALTER TABLE zone_info DROP COLUMN name;

    RAISE NOTICE 'gave % zones ids', zones;
END
$zoneids$;
