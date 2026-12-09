package com.naturalist.seeder;

import com.naturalist.authority.eol.traits.EolInheritedTraitSeeder;
import com.naturalist.authority.eol.traits.EolTermSeeder;
import com.naturalist.authority.eol.traits.EolTraitMetadataSeeder;
import com.naturalist.authority.eol.traits.EolTraitReleaseSeeder;
import com.naturalist.authority.eol.traits.EolTraitResourceSeeder;
import com.naturalist.authority.eol.traits.EolTraitSeeder;
import com.naturalist.data.NaturalistDatabase;

import javax.sql.DataSource;

/**
 * Seeds the EOL TraitBank sample into its own Postgres schema, {@code eol_traits}: terms (parents first), then the
 * resources, the metadata and the trait records that refer to them, the inherited-record links, and the release
 * record. Each seeder commits its own session. Touches nothing in {@code public}.
 */
final class EolTraitsSeeding {

    static final String SCHEMA = "eol_traits";

    static final String DDL = "schema/eol-traits.sql";

    private EolTraitsSeeding() {
    }

    static void seed(DataSource dataSource, NaturalistDatabase database) {
        Seeding.applySchema(dataSource, DDL, SCHEMA);
        EolTermSeeder.seed(dataSource, database);
        EolTraitResourceSeeder.seed(dataSource, database);
        EolTraitMetadataSeeder.seed(dataSource, database);
        EolTraitSeeder.seed(dataSource, database);
        EolInheritedTraitSeeder.seed(dataSource, database);
        EolTraitReleaseSeeder.seed(dataSource, database);
    }
}
