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
 * {@code chemistry}, {@code library}, {@code clades}, {@code plants}, {@code insects}, {@code arachnids}, {@code vertebrates}, {@code zone}, {@code photos}, {@code sensors}, {@code ecology}, {@code eol}: the EOL hierarchy and traits) to seed only those —
 * e.g. {@code -Dexec.args="insects photos"}. Reseed {@code photos} together with {@code insects}, {@code plants} and
 * {@code arachnids}: their catalogue images refer to photo rows by id, and the photos seed recreates those rows, so
 * seeding one side alone leaves the image links broken.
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
        if (only.isEmpty() || only.contains("clades")) CladesSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("plants")) PlantsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("insects")) InsectsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("arachnids")) ArachnidsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("vertebrates")) VertebratesSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("garden")) GardenSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("zone")) ZoneSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("photos")) PhotosSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("sensors")) SensorsSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("ecology")) EcologySeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("soil")) SoilSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("usage")) UsageSeeding.seed(dataSource, database);
        if (only.isEmpty() || only.contains("eol")) {
            EolSeeding.seed(dataSource, database);
            EolTraitsSeeding.seed(dataSource, database);
        }

        if (!only.isEmpty() && Set.of("eol", "clades", "zone", "photos", "sensors", "ecology").containsAll(only)) {
            // Neither the EOL hierarchy and traits (their own schemas), nor clades, nor the zone catalogue, nor the photos table, nor the sensors, nor the ecology log feed the public catalog view or the photo store,
            // so a run for them alone has nothing more to rebuild and leaves every other table as it found it.
            System.out.println("Seed complete (" + String.join(", ", only) + ").");
            return;
        }

        CatalogSeeding.apply(dataSource);   // always last: rebuilds the fan-in view over per-domain views
        Seeding.conformPhotos();

        System.out.println("Seed complete" + (only.isEmpty() ? "" : " (" + String.join(", ", only) + ")") + ".");
    }
}
