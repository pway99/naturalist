package com.naturalist.seeder;

import com.naturalist.clades.CladeSeeder;
import com.naturalist.data.NaturalistDatabase;

import javax.sql.DataSource;

/**
 * Seeds the clades domain: the 32 curated clades with their lower boundaries, then the references that recognise
 * them. Clades name library citations by slug, with no FK across domains, so library need not be seeded first; the
 * seeder still runs after it, in the order the domains depend on each other.
 */
final class CladesSeeding {

    private CladesSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/clades.sql");
        loadData(dataSource, database);
    }

    /** Loads the data only, into a schema that already exists. */
    static void loadData(DataSource dataSource, NaturalistDatabase database) {
        CladeSeeder.seed(dataSource, database);
    }
}
