package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneCatalogueSeeder;

import javax.sql.DataSource;

/** Seeds the zone catalogue: the {@code zone_info} and {@code sub_zone} tables. */
final class ZoneSeeding {

    private ZoneSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/zone.sql");
        ZoneCatalogueSeeder.seed(dataSource, database);
    }
}
