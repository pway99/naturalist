package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ecology.journal.EcologyCatalogueSeeder;

import javax.sql.DataSource;

/** Seeds the ecology journal: the sighting, stakeout and story tables and their children. */
final class EcologySeeding {

    private EcologySeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/ecology.sql");
        EcologyCatalogueSeeder.seed(dataSource, database);
    }
}
