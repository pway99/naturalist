package com.naturalist.seeder;

import com.naturalist.observability.Observer;
import com.naturalist.persistence.test.SchemaApplier;
import com.naturalist.resilience.Resilience;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.data.FileName;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.IOException;

/** Shared helper for the per-domain seeders. */
final class Seeding {

    private static final Observer observer = Observer.forClass(Seeding.class);

    private Seeding() {
    }

    /** Drop + recreate a domain's tables from its {@code schema/*.sql} DDL resource. */
    static void applySchema(DataSource dataSource, String resource) {
        try (Connection connection = dataSource.getConnection()) {
            // SchemaApplier commits explicitly, so autoCommit must be off or Postgres rejects it.
            connection.setAutoCommit(false);
            SchemaApplier.applyResource(connection, resource);
        } catch (Exception e) {
            throw new IllegalStateException("Failed applying schema " + resource, e);
        }
    }

    /**
     * Drop + recreate the tables of a schema-qualified area from its {@code schema/*.sql} DDL resource, inside the
     * Postgres schema {@code schemaName}: created if absent, made the {@code search_path} while the unqualified DDL
     * runs, and the {@code search_path} is put back to {@code public} afterwards. Nothing outside {@code schemaName}
     * is touched.
     */
    static void applySchema(DataSource dataSource, String resource, String schemaName) {
        observer.arguments("applySchema", i -> i
                .notBlank(resource, "resource")
                .notBlank(schemaName, "schemaName")
                .isTrue(schemaName != null && schemaName.matches("[a-z][a-z0-9_]*"), "schemaNameIsAnIdentifier"))
                .throwWhenInvalid();
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA IF NOT EXISTS " + schemaName);
                statement.execute("SET search_path TO " + schemaName);
                connection.commit();
                SchemaApplier.applyResource(connection, resource);
            } finally {
                try (Statement reset = connection.createStatement()) {
                    reset.execute("SET search_path TO public");
                    connection.commit();
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed applying schema " + resource + " in " + schemaName, e);
        }
    }

    /**
     * Copy each seed photo the seeded image rows name from the classpath resource
     * {@code <space>/images/<name>} into the image store's root ({@code naturalist.images.root},
     * default {@code data/images}, relative to the working directory) under {@code <space>/}, so the
     * app serves them from disk like any upload. A file already present is left alone. A row whose
     * photo is neither present nor on the classpath fails the seed: it would show as a broken image on
     * a public catalog page, so every seeded image row must ship its photo under {@code <space>/images/}.
     */
    static void copySeedPhotos(String space, Collection<FileName> names) {
        Path directory = Path.of(
                System.getProperty("naturalist.images.root", "data/images")).resolve(space);
        int copied = 0;
        int present = 0;
        List<String> missing = new ArrayList<>();
        try {
            Files.createDirectories(directory);
            for (FileName name : names) {
                Path target = directory.resolve(NamedValues.value(name));
                if (Files.exists(target)) {
                    present++;
                    continue;
                }
                try (InputStream in = Seeding.class.getClassLoader()
                             .getResourceAsStream(space + "/images/" + NamedValues.value(name))) {
                    if (in == null) {
                        missing.add(NamedValues.value(name));
                        continue;
                    }
                    Files.copy(in, target);
                    copied++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed copying " + space + " seed photos to " + directory, e);
        }
        System.out.println("Seed photos (" + space + "): copied " + copied + ", present " + present);
        if (!missing.isEmpty()) {
            throw new IllegalStateException(missing.size() + " seeded " + space + " image rows have no photo under "
                    + space + "/images/ on the classpath or in " + directory + ": " + missing);
        }
    }

    /**
     * Conform every photo in the image store's root ({@code naturalist.images.root}, default {@code data/images}) for the
     * {@code insects}, {@code arachnids} and {@code plants} spaces: a photo over 1024 px is downscaled in place and a
     * missing tile is written, through the store's own {@code conform}. Idempotent, so it runs on every seed and every {@code db-init},
     * whether or not the database step ran; that is how photos already in a deployment's volume reach the limit.
     */
    static void conformPhotos() {
        FilesystemImageStore store = new FilesystemImageStore(
                Path.of(System.getProperty("naturalist.images.root", "data/images")), Resilience.noOp());
        for (String space : List.of("insects", "arachnids", "plants")) {
            FilesystemImageStore.ConformReport report = store.conform(space);
            System.out.println("Photos conformed (" + space + "): downscaled " + report.downscaled()
                    + ", tiled " + report.tiled() + ", unchanged " + report.unchanged()
                    + (report.undecodable().isEmpty() ? "" : ", undecodable (left as they are): " + String.join(", ", report.undecodable())));
        }
    }
}
