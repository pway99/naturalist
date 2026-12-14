-- Sensors schema: the soil sensors and their readings. A reading belongs to its sensor (a real FK on the sensor's numeric id, so a
-- reading never outlives or precedes it). zone_name and sub_zone_name are soft cross-domain references (zone owns
-- them, and a reading must be found by zone alone), so they are plain columns with NO FK. The reading's id is the
-- client-generated UUIDv7, so it is the primary key. The index on (zone_name, recorded_at) serves the one select
-- that finds the readings of a set of zones within a window.

DROP TABLE IF EXISTS sensor_reading;
DROP TABLE IF EXISTS sensor;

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
