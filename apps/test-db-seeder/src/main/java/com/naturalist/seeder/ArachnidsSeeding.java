package com.naturalist.seeder;

import com.naturalist.arachnids.ArachnidFamilySeeder;
import com.naturalist.arachnids.ArachnidGenusSeeder;
import com.naturalist.arachnids.ArachnidImageSeeder;
import com.naturalist.arachnids.ArachnidImageTestEntitySource;
import com.naturalist.arachnids.ArachnidObservationSeeder;
import com.naturalist.arachnids.ArachnidOrderSeeder;
import com.naturalist.arachnids.ArachnidSpeciesSeeder;
import com.naturalist.data.NaturalistDatabase;

import javax.sql.DataSource;

/**
 * Seeds the arachnids domain in foreign-key order: the rank chain (order→family→genus→species) first,
 * then observations before the images that reference them. Each seeder commits its own session, so a
 * parent is durable before its child seeder runs.
 */
final class ArachnidsSeeding {

    private ArachnidsSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/arachnids.sql");
        loadData(dataSource, database);
    }

    /** Loads the data only, into a schema that already exists. */
    static void loadData(DataSource dataSource, NaturalistDatabase database) {
        ArachnidOrderSeeder.seed(dataSource, database);
        ArachnidFamilySeeder.seed(dataSource, database);
        ArachnidGenusSeeder.seed(dataSource, database);
        ArachnidSpeciesSeeder.seed(dataSource, database);
        ArachnidObservationSeeder.seed(dataSource, database);
        ArachnidImageSeeder.seed(dataSource, database);
        Seeding.copySeedPhotos("arachnids", database.getNamed(ArachnidImageTestEntitySource.class)
                .entityStream().map(image -> image.photo()).toList(), database);
    }
}
