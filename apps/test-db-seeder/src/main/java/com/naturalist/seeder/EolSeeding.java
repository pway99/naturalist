package com.naturalist.seeder;

import com.naturalist.authority.eol.hierarchy.EolHierarchyReleaseSeeder;
import com.naturalist.authority.eol.hierarchy.EolSynonymSeeder;
import com.naturalist.authority.eol.hierarchy.EolTaxonSeeder;
import com.naturalist.data.NaturalistDatabase;

import javax.sql.DataSource;

/**
 * Seeds the EOL hierarchy slice into its own Postgres schema, {@code eol_hierarchy}: taxa (root first), then the
 * synonyms that reference them, then the release record. Each seeder commits its own session. Touches nothing in
 * {@code public}.
 */
final class EolSeeding {

    static final String SCHEMA = "eol_hierarchy";

    private EolSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, "schema/eol.sql", SCHEMA);
        EolTaxonSeeder.seed(dataSource, database);
        EolSynonymSeeder.seed(dataSource, database);
        EolHierarchyReleaseSeeder.seed(dataSource, database);
    }
}
