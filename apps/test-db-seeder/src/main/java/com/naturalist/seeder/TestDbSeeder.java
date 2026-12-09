package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.test.RdbmsDataSource;

import javax.sql.DataSource;
import java.util.Set;

/**
 * Materializes the JSON seed into the standing Postgres. Run after cloning and whenever seed JSON
 * or DDL changes. Each domain is a self-contained seeder class (applies its own schema, then its
 * data) so one can be run or fixed in isolation. Idempotent: every domain drops + recreates its
 * tables before reseeding.
 *
 * <p>With no arguments, seeds every domain. Pass domain names ({@code naturalists}, {@code accounts},
 * {@code chemistry}, {@code library}, {@code plants}, {@code insects}, {@code arachnids}, {@code eol}) to seed only those —
 * e.g. {@code -Dexec.args="insects"}.
 */
public final class TestDbSeeder {

    public static void main(String[] args) {
        Set<String> only = Set.of(args);

        // RdbmsDataSource.shared() is a process-wide singleton, intentionally never closed here:
        // the process exits right after main() returns and Hikari's pool threads are daemon
        // threads, so nothing hangs. Do NOT wrap it in try-with-resources — that would tear the
        // shared pool down for anything else in the JVM.
        DataSource dataSource = RdbmsDataSource.shared();
        NaturalistDatabase database = NaturalistDatabase.create();

        if (only.isEmpty() || only.contains("naturalists")) NaturalistSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("accounts")) AccountSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("chemistry")) ChemistrySeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("library")) LibrarySeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("plants")) PlantsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("insects")) InsectsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("arachnids")) ArachnidsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("garden")) GardenSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("soil")) SoilSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("usage")) UsageSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("eol")) EolSeeding.seed(dataSource, database);

        if (only.equals(Set.of("eol"))) {
            // The EOL hierarchy lives in its own schema: the public catalog view and the photo store have nothing to
            // rebuild, so a run for it alone leaves public as it found it.
            System.out.println("Seed complete (eol).");
            return;
        }

        CatalogSeeding.apply(dataSource);   // always last: rebuilds the fan-in view over per-domain views
        Seeding.conformPhotos();

        System.out.println("Seed complete" + (only.isEmpty() ? "" : " (" + String.join(", ", only) + ")") + ".");
    }
}
