-- One-off: add the sensors and their readings to a database db-init built before them (2026-12-13, ecology log).
-- Runbook: docs/runbooks/local-stack.md, "Adding the sensors (one-off)".
--
-- It creates the tables sensor and sensor_reading, empty, with their indexes, exactly as
-- domains/sensors/sensors-repository-rdbms/src/main/resources/schema/sensors.sql defines them (without its DROPs), so
-- db-init's drift check passes afterwards. db-init loads no sensor records (as it loads no garden or soil records),
-- so neither does this.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when either table already exists. It is one DO block, so it is one
-- statement and one transaction: it either adds everything or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that composes the sensors.

DO $sensors$
DECLARE
    existing TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('sensor') IS NOT NULL THEN existing := existing || 'sensor'::TEXT; END IF;
    IF to_regclass('sensor_reading') IS NOT NULL THEN existing := existing || 'sensor_reading'::TEXT; END IF;
    IF cardinality(existing) > 0 THEN
        RAISE EXCEPTION 'Refusing to add the sensors: % already exist(s). Nothing was changed.',
            array_to_string(existing, ', ');
    END IF;

    CREATE TABLE sensor (
        id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                     VARCHAR(64) NOT NULL UNIQUE,
        model                    VARCHAR(16) NOT NULL,
        zone_name                VARCHAR(64) NOT NULL,             -- soft ref to zone_info.name, no FK
        sub_zone_name            VARCHAR(64),                      -- nullable soft ref to sub_zone.name, no FK
        depth_inches             NUMERIC     NOT NULL,
        installed_date           DATE        NOT NULL,
        last_relocated_date      DATE,
        custom_calibration_mode  BOOLEAN     NOT NULL,
        ad_value_at_zero_moisture INTEGER,
        ad_value_at_saturation   INTEGER,
        notes                    TEXT
    );

    CREATE INDEX sensor_zone_name_idx ON sensor (zone_name);

    CREATE TABLE sensor_reading (
        id                UUID             PRIMARY KEY,
        sensor_id         BIGINT           NOT NULL REFERENCES sensor (id),
        zone_name         VARCHAR(64)      NOT NULL,                -- soft ref to zone_info.name, no FK
        sub_zone_name     VARCHAR(64),                              -- nullable soft ref to sub_zone.name, no FK
        recorded_at       TIMESTAMPTZ      NOT NULL,
        ad_value          INTEGER          NOT NULL,
        moisture_percent  NUMERIC          NOT NULL,
        ec_ds_per_meter   NUMERIC,
        temperature_celsius NUMERIC,
        notes             TEXT
    );

    CREATE INDEX sensor_reading_zone_name_recorded_at_idx ON sensor_reading (zone_name, recorded_at);
    CREATE INDEX sensor_reading_sensor_id_idx ON sensor_reading (sensor_id);

    RAISE NOTICE 'added the sensors tables';
END
$sensors$;
