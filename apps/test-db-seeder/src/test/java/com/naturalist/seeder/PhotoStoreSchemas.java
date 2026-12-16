package com.naturalist.seeder;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The scratch schemas {@link PhotoIdsMigrationIT} and {@link PhotoMigrationIT} work in: the database as it stood before
 * the photo store ({@code photo-store/before.sql}) and as it stands after the 2026-12-16 scripts and the photo migration
 * ({@code photo-store/after.sql}), both frozen copies, plus the scripts themselves and the reads the tests compare. Every
 * schema is built on the test's own connection, inside the extension's rolled-back transaction.
 */
final class PhotoStoreSchemas {

    static final String BEFORE = "photo_store_before";

    static final String AFTER = "photo_store_after";

    static final Path PHOTOS_SCRIPT = Path.of("../../deploy/migrations/2026-12-16-photos.sql");

    static final Path JOURNAL_ZONE_SCRIPT = Path.of("../../deploy/migrations/2026-12-16-journal-zone-photo-ids.sql");

    static final Path ORGANISM_SCRIPT = Path.of("../../deploy/migrations/2026-12-16-organism-image-photo-ids.sql");

    /** The tables whose rows named a file of their own and now name a photo. */
    static final List<String> PHOTO_TABLES = List.of("sighting_photo", "zone_photo", "insect_image", "plant_image",
            "arachnid_image");

    private final Connection connection;

    PhotoStoreSchemas(Connection connection) {
        this.connection = connection;
    }

    /** Creates {@value #BEFORE} from the frozen before-schema and leaves the search_path on it alone. */
    void createBefore() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + BEFORE);
            statement.execute("SET LOCAL search_path TO " + BEFORE);
            for (String ddl : withoutDrops(resource("photo-store/before.sql"))) {
                statement.execute(ddl);
            }
        }
    }

    /** Creates {@value #AFTER} from the frozen after-schema, then puts the search_path back on {@value #BEFORE}. */
    void createAfter() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + AFTER);
            statement.execute("SET LOCAL search_path TO " + AFTER);
            for (String ddl : withoutDrops(resource("photo-store/after.sql"))) {
                statement.execute(ddl);
            }
            statement.execute("SET LOCAL search_path TO " + BEFORE);
        }
    }

    void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    void run(Path script) throws SQLException {
        execute(read(script));
    }

    /** The three 2026-12-16 scripts, in the runbook's order. */
    void runTheScripts() throws SQLException {
        run(PHOTOS_SCRIPT);
        run(JOURNAL_ZONE_SCRIPT);
        run(ORGANISM_SCRIPT);
    }

    /** A refused run aborts the test's transaction, so it runs under a savepoint that is rolled back before the failure is rethrown. */
    void runRecoveringFromRefusal(Path script) throws SQLException {
        Savepoint savepoint = connection.setSavepoint();
        try {
            run(script);
        } catch (SQLException refused) {
            connection.rollback(savepoint);
            throw refused;
        }
    }

    /** The columns, indexes and constraints of {@value #BEFORE}, then every row of the photo tables and of photo. */
    List<String> snapshot() throws SQLException {
        return snapshot(PHOTO_TABLES);
    }

    /** As {@link #snapshot()}, with the rows of {@code tables} only (a test that dropped one of the photo tables). */
    List<String> snapshot(List<String> tables) throws SQLException {
        List<String> snapshot = new ArrayList<>(columns(BEFORE));
        snapshot.addAll(indexes(BEFORE));
        snapshot.addAll(constraints(BEFORE));
        for (String table : tables) {
            snapshot.addAll(strings("SELECT '" + table + " ' || t::text FROM " + table + " t ORDER BY 1"));
        }
        if (!strings("SELECT to_regclass('photo')::text").contains(null)) {
            snapshot.addAll(strings("SELECT 'photo ' || p::text FROM photo p ORDER BY 1"));
        }
        return snapshot;
    }

    List<String> columns(String schema) throws SQLException {
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + schema + "' ORDER BY 1");
    }

    List<String> indexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes"
                + " WHERE schemaname = '" + schema + "' ORDER BY 1");
    }

    List<String> constraints(String schema) throws SQLException {
        return strings("SELECT r.relname || ' ' || c.conname || ' ' || replace(pg_get_constraintdef(c.oid), '" + schema + ".', '')"
                + " FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace JOIN pg_class r ON r.oid = c.conrelid"
                + " WHERE n.nspname = '" + schema + "' ORDER BY 1");
    }

    /** The columns of one table of {@value #BEFORE}, as {@code column type nullable}. */
    List<String> columnsOf(String table) throws SQLException {
        return strings("SELECT column_name || ' ' || data_type || ' ' || is_nullable FROM information_schema.columns"
                + " WHERE table_schema = '" + BEFORE + "' AND table_name = '" + table + "' ORDER BY 1");
    }

    List<String> strings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }

    static String read(Path script) {
        try {
            return Files.readString(script, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Splits on {@code ;} as the schema applier does, and leaves out every {@code DROP}. */
    private static List<String> withoutDrops(String sql) {
        return Arrays.stream(sql.split(";")).filter(statement -> !statement.isBlank())
                .filter(statement -> !withoutComments(statement).toUpperCase(Locale.ROOT).startsWith("DROP "))
                .filter(statement -> !withoutComments(statement).isEmpty())
                .toList();
    }

    private static String withoutComments(String statement) {
        return statement.lines().filter(line -> !line.strip().startsWith("--"))
                .reduce("", (all, line) -> all + line + "\n").strip();
    }

    private static String resource(String name) {
        try (InputStream in = PhotoStoreSchemas.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
