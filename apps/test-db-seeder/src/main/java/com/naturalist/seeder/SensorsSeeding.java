package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.sensors.SensorCatalogueSeeder;

import javax.sql.DataSource;

/** Seeds the sensors domain: the {@code sensor} and {@code sensor_reading} tables. */
final class SensorsSeeding {

    private SensorsSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/sensors.sql");
        SensorCatalogueSeeder.seed(dataSource, database);
    }
}
