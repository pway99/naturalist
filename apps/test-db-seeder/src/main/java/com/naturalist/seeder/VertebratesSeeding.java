package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.vertebrates.VertebrateActivitySeeder;
import com.naturalist.vertebrates.VertebrateDietSeeder;
import com.naturalist.vertebrates.VertebrateFamilySeeder;
import com.naturalist.vertebrates.VertebrateGenusSeeder;
import com.naturalist.vertebrates.VertebrateOrderSeeder;
import com.naturalist.vertebrates.VertebrateSpeciesSeeder;
import com.naturalist.vertebrates.bird.BirdNestingSeeder;
import com.naturalist.vertebrates.reptile.ReptileBirthSeeder;
import com.naturalist.vertebrates.reptile.ReptileVenomSeeder;

import javax.sql.DataSource;

/**
 * Seeds the vertebrates domain: the rank chain in foreign-key order, then the facts about its ranks. Each seeder
 * commits its own session, so a parent is durable before its child seeder runs.
 */
final class VertebratesSeeding {

    private VertebratesSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/vertebrates.sql");
        loadData(dataSource, database);
    }

    /** Loads the data only, into a schema that already exists. */
    static void loadData(DataSource dataSource, NaturalistDatabase database) {
        VertebrateOrderSeeder.seed(dataSource, database);
        VertebrateFamilySeeder.seed(dataSource, database);
        VertebrateGenusSeeder.seed(dataSource, database);
        VertebrateSpeciesSeeder.seed(dataSource, database);
        VertebrateDietSeeder.seed(dataSource, database);
        VertebrateActivitySeeder.seed(dataSource, database);
        BirdNestingSeeder.seed(dataSource, database);
        ReptileVenomSeeder.seed(dataSource, database);
        ReptileBirthSeeder.seed(dataSource, database);
    }
}
