package com.naturalist.seeder;

import com.naturalist.observability.Observer;
import com.naturalist.persistence.test.SchemaApplier;
import com.naturalist.resilience.Resilience;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.PhotoTestEntitySource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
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
     * Copy the file of each seed catalogue photo the seeded image rows refer to into the photo store's space
     * ({@value PhotoSettings#IMAGE_SPACE}) under the image store's root ({@code naturalist.images.root}, default
     * {@code data/images}, relative to the working directory), named as its {@code photos/photos.json} row records, so
     * {@code /photos/{id}} serves it from disk like any upload. The bytes ship on the classpath as
     * {@code <space>/images/<file>}, where {@code space} is the organism domain whose fixtures hold them. A file already
     * present is left alone. A photo with no row in {@code photos.json}, or whose file is neither present nor on the
     * classpath, fails the seed: it would show as a broken image on a public catalog page.
     */
    static void copySeedPhotos(String space, Collection<PhotoId> photos, NaturalistDatabase database) {
        Set<PhotoId> wanted = Set.copyOf(photos);
        // one pass over the photo fixtures for every photo the images refer to
        Map<PhotoId, Photo> rows = database.getNamed(PhotoTestEntitySource.class).entityStream()
                .filter(photo -> wanted.contains(photo.id()))
                .collect(Collectors.toMap(Photo::id, photo -> photo));
        Path directory = Path.of(
                System.getProperty("naturalist.images.root", "data/images")).resolve(PhotoSettings.IMAGE_SPACE);
        int copied = 0;
        int present = 0;
        List<String> missing = new ArrayList<>();
        try {
            Files.createDirectories(directory);
            for (PhotoId id : wanted) {
                Photo photo = rows.get(id);
                if (photo == null) {
                    missing.add("no photo row " + NamedValues.value(id));
                    continue;
                }
                String file = NamedValues.value(photo.file());
                Path target = directory.resolve(file);
                if (Files.exists(target)) {
                    present++;
                    continue;
                }
                try (InputStream in = Seeding.class.getClassLoader()
                             .getResourceAsStream(space + "/images/" + file)) {
                    if (in == null) {
                        missing.add(file);
                        continue;
                    }
                    Files.copy(in, target);
                    copied++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed copying " + space + " seed photos to " + directory, e);
        }
        System.out.println("Seed photos (" + space + " into " + PhotoSettings.IMAGE_SPACE + "): copied " + copied
                + ", present " + present);
        if (!missing.isEmpty()) {
            throw new IllegalStateException(missing.size() + " seeded " + space + " image rows have no photo under "
                    + space + "/images/ on the classpath or in " + directory + ": " + missing);
        }
    }

    /**
     * Conform every photo in the image store's root ({@code naturalist.images.root}, default {@code data/images}) for the
     * {@code photos} space (the photo store's, where the seed catalogue photos land) and the legacy {@code insects},
     * {@code arachnids} and {@code plants} spaces: a photo over 1024 px is downscaled in place and a
     * missing tile is written, through the store's own {@code conform}. Idempotent, so it runs on every seed and every {@code db-init},
     * whether or not the database step ran; that is how photos already in a deployment's volume reach the limit.
     */
    static void conformPhotos() {
        FilesystemImageStore store = new FilesystemImageStore(
                Path.of(System.getProperty("naturalist.images.root", "data/images")), Resilience.noOp());
        for (String space : List.of(PhotoSettings.IMAGE_SPACE, "insects", "arachnids", "plants")) {
            FilesystemImageStore.ConformReport report = store.conform(space);
            System.out.println("Photos conformed (" + space + "): downscaled " + report.downscaled()
                    + ", tiled " + report.tiled() + ", unchanged " + report.unchanged()
                    + (report.undecodable().isEmpty() ? "" : ", undecodable (left as they are): " + String.join(", ", report.undecodable())));
        }
    }
}
