package com.naturalist.seeder;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.photos.PhotoCatalogueSeeder;
import com.naturalist.secrets.FileSecretProvider;
import com.naturalist.secrets.SecretName;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
import java.util.Map;
import java.util.TreeMap;
import org.apache.commons.lang3.StringUtils;

/**
 * Creates a deployment's database: every domain's schema, then the public catalog, with the catalogue photos its
 * images refer to (no owner, public). Unlike {@link TestDbSeeder} it never drops anything and loads no accounts,
 * naturalists, garden, zone, naturalists' photos, sensors, ecology or soil records, so it is safe to run on every start
 * of a deployment.
 *
 * <p>The database decides what happens. Empty, it is initialized and a marker row records
 * completion. Already marked, its columns are compared with the ones the schema files declare: the same,
 * this exits successfully without changing it; different, it refuses and exits non-zero, naming every
 * difference, so the app does not start against a schema its mappers no longer match. Holding tables but
 * no marker, it may be live data or a failed earlier run, and this refuses and exits non-zero. Applying
 * later schema changes is out of scope: the project has no migration tool yet, so a difference is
 * repaired by hand (or by starting again from an empty database).
 *
 * <p>Connection settings are the system properties {@code naturalist.db.url} and
 * {@code naturalist.db.username}, deliberately with no default so it can never reach the standing
 * test database by accident. The credential is the {@code database-credential} file in
 * {@code naturalist.secrets.directory} (ADR-028). Seed photos go to {@code naturalist.images.root}.
 */
public final class DeploymentDbInitializer {
    private static final String CREDENTIAL = "database-credential";

    private static final String MARKER_TABLE = "deployment_initialization";

    /** Where {@link #drift} builds the declared schema, inside a savepoint it always rolls back. */
    private static final String EXPECTED_SCHEMA = "naturalist_expected";

    private static final String COLUMNS = "SELECT table_name, column_name, data_type, is_nullable"
            + " FROM information_schema.columns WHERE table_schema = '%s'";

    /** Where {@link #drift} builds the EOL hierarchy's declared schema, beside {@value #EXPECTED_SCHEMA}. */
    private static final String EXPECTED_EOL_SCHEMA = "naturalist_expected_eol";

    /** The EOL hierarchy's DDL, applied inside its own Postgres schema, never in {@code public}. */
    private static final String EOL_DDL = "schema/eol.sql";

    /** Where {@link #drift} builds the EOL traits' declared schema, beside {@value #EXPECTED_EOL_SCHEMA}. */
    private static final String EXPECTED_EOL_TRAITS_SCHEMA = "naturalist_expected_eol_traits";

    /** In dependency order: {@code catalog} is last because its view reads the domains' views. */
    static final List<String> SCHEMAS = List.of("naturalists", "accounts", "chemistry", "library", "clades", "plants", "insects", "arachnids", "vertebrates", "garden", "zone", "photos", "sensors", "ecology", "soil", "usage", "catalog");

    private DeploymentDbInitializer() {
    }

    public static void main(String[] args) throws SQLException {
        HikariConfig config = deploymentDatabase("naturalist-init");
        config.setMaximumPoolSize(4);

        try (HikariDataSource dataSource = new HikariDataSource(config)) {
            switch (stateOf(dataSource)) {
                case INITIALIZED -> {
                    requireNoDrift(dataSource);
                    System.out.println("Database already initialized and matches the schema; conforming photos.");
                }
                case NOT_EMPTY -> throw new IllegalStateException(
                        "Refusing to initialize: the database holds tables but no " + MARKER_TABLE
                                + " record, so it is either live data or a failed earlier run. Nothing was changed.");
                case EMPTY -> {
                    initialize(dataSource);
                    System.out.println("Database initialized.");
                }
            }
        }

        // On every start, whether or not the database step ran, so photos already in the volume reach the limit too.
        Seeding.conformPhotos();
    }

    private enum State {
        EMPTY,
        INITIALIZED,
        NOT_EMPTY
    }

    private static State stateOf(DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            long marked = count(statement, "SELECT count(*) FROM information_schema.tables"
                    + " WHERE table_schema = 'public' AND table_name = '" + MARKER_TABLE + "'");
            if (marked > 0 && count(statement, "SELECT count(*) FROM " + MARKER_TABLE) > 0) {
                return State.INITIALIZED;
            }
            long tables = count(statement, "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'");
            return tables == 0 ? State.EMPTY : State.NOT_EMPTY;
        }
    }

    private static long count(Statement statement, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static void initialize(DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String schema : SCHEMAS) {
                for (String ddl : withoutDrops(read("schema/" + schema + ".sql"))) {
                    statement.execute(ddl);
                }
            }
            createInOwnSchema(statement, EolSeeding.SCHEMA, EOL_DDL);
            createInOwnSchema(statement, EolTraitsSeeding.SCHEMA, EolTraitsSeeding.DDL);
        }

        NaturalistDatabase database = NaturalistDatabase.create();
        ChemistrySeeding.loadData(dataSource, database);
        LibrarySeeding.loadData(dataSource, database);
        CladesSeeding.loadData(dataSource, database);
        PlantsSeeding.loadData(dataSource, database);
        InsectsSeeding.loadData(dataSource, database);
        ArachnidsSeeding.loadData(dataSource, database);
        VertebratesSeeding.loadData(dataSource, database);
        PhotoCatalogueSeeder.seedCatalogue(dataSource, database);
        UsageSeeding.loadData(dataSource, database);

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + MARKER_TABLE + " (completed_at TIMESTAMPTZ NOT NULL)");
            statement.execute("INSERT INTO " + MARKER_TABLE + " VALUES (now())");
        }
    }

    /**
     * An area's empty tables (the EOL hierarchy's, the EOL traits'), in its own schema. The search_path is put back to
     * {@code public}.
     */
    private static void createInOwnSchema(Statement statement, String schema, String ddlResource) throws SQLException {
        statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
        statement.execute("SET search_path TO " + schema);
        try {
            for (String ddl : withoutDrops(read(ddlResource))) {
                statement.execute(ddl);
            }
        } finally {
            statement.execute("SET search_path TO public");
        }
    }

    private static void requireNoDrift(DataSource dataSource) throws SQLException {
        List<String> drift;
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                drift = drift(connection);
            } finally {
                connection.rollback();
            }
        }
        if (!drift.isEmpty()) {
            throw new IllegalStateException("Refusing to start: the database's columns differ from the schema files,"
                    + " and the project has no migration tool to apply the change. Nothing was changed."
                    + " Repair the database by hand, or start again from an empty one:\n  "
                    + String.join("\n  ", drift));
        }
    }

    /**
     * Each column that the schema files declare and {@code connection}'s {@code public} schema lacks ({@code missing ...})
     * or holds with another type or nullability ({@code differs ...}), and each column {@code public} holds that they do
     * not declare ({@code unexpected ...}), as {@code table.column type NULL|NOT NULL}, tables and views alike; the marker
     * table is not compared. The EOL hierarchy's columns are compared in schema {@value EolSeeding#SCHEMA}, named
     * {@code eol_hierarchy.table.column}, and the EOL traits' in {@value EolTraitsSeeding#SCHEMA}, named
     * {@code eol_traits.table.column}. The declared schemas are built in {@value #EXPECTED_SCHEMA},
     * {@value #EXPECTED_EOL_SCHEMA} and {@value #EXPECTED_EOL_TRAITS_SCHEMA} inside a savepoint that is always rolled
     * back, so {@code connection} must not be in auto-commit mode, and nothing it holds is changed.
     */
    static List<String> drift(Connection connection) throws SQLException {
        Map<String, String> actual = columns(connection, "public");
        actual.keySet().removeIf(column -> column.startsWith(MARKER_TABLE + "."));
        actual.putAll(inSchema(EolSeeding.SCHEMA, columns(connection, EolSeeding.SCHEMA)));
        actual.putAll(inSchema(EolTraitsSeeding.SCHEMA, columns(connection, EolTraitsSeeding.SCHEMA)));
        Map<String, String> expected;
        Savepoint savepoint = connection.setSavepoint();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED_SCHEMA);
            statement.execute("SET LOCAL search_path TO " + EXPECTED_SCHEMA + ", public");
            for (String schema : SCHEMAS) {
                for (String ddl : withoutDrops(read("schema/" + schema + ".sql"))) {
                    statement.execute(ddl);
                }
            }
            expected = columns(connection, EXPECTED_SCHEMA);
            statement.execute("CREATE SCHEMA " + EXPECTED_EOL_SCHEMA);
            statement.execute("SET LOCAL search_path TO " + EXPECTED_EOL_SCHEMA);
            for (String ddl : withoutDrops(read(EOL_DDL))) {
                statement.execute(ddl);
            }
            expected.putAll(inSchema(EolSeeding.SCHEMA, columns(connection, EXPECTED_EOL_SCHEMA)));
            statement.execute("CREATE SCHEMA " + EXPECTED_EOL_TRAITS_SCHEMA);
            statement.execute("SET LOCAL search_path TO " + EXPECTED_EOL_TRAITS_SCHEMA);
            for (String ddl : withoutDrops(read(EolTraitsSeeding.DDL))) {
                statement.execute(ddl);
            }
            expected.putAll(inSchema(EolTraitsSeeding.SCHEMA, columns(connection, EXPECTED_EOL_TRAITS_SCHEMA)));
        } finally {
            connection.rollback(savepoint);
        }
        List<String> drift = new ArrayList<>();
        expected.forEach((column, declared) -> {
            String held = actual.get(column);
            if (held == null) {
                drift.add("missing " + column + declared);
            } else if (!held.equals(declared)) {
                drift.add("differs " + column + held + ", declared" + declared);
            }
        });
        actual.forEach((column, held) -> {
            if (!expected.containsKey(column)) {
                drift.add("unexpected " + column + held);
            }
        });
        return drift;
    }

    /** The same columns keyed {@code schema.table.column}, so the EOL hierarchy's and traits' tables read apart from {@code public}'s. */
    private static Map<String, String> inSchema(String schema, Map<String, String> columns) {
        Map<String, String> qualified = new TreeMap<>();
        columns.forEach((column, declared) -> qualified.put(schema + "." + column, declared));
        return qualified;
    }

    /** Keyed {@code table.column}, valued {@code " type NULL|NOT NULL"}, in name order. */
    private static Map<String, String> columns(Connection connection, String schema) throws SQLException {
        Map<String, String> columns = new TreeMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(COLUMNS.formatted(schema))) {
            while (rows.next()) {
                columns.put(rows.getString("table_name") + "." + rows.getString("column_name"),
                        " " + rows.getString("data_type") + ("YES".equals(rows.getString("is_nullable")) ? " NULL" : " NOT NULL"));
            }
        }
        return columns;
    }

    /** Splits on {@code ;} as {@code SchemaApplier} does, and leaves out every {@code DROP}. */
    private static List<String> withoutDrops(String sql) {
        return Arrays.stream(sql.split(";"))
                .filter(statement -> !statement.isBlank())
                .filter(statement -> !withoutLeadingComments(statement).toUpperCase(Locale.ROOT).startsWith("DROP "))
                .toList();
    }

    private static String withoutLeadingComments(String statement) {
        String remaining = statement.strip();
        while (remaining.startsWith("--")) {
            int lineEnd = remaining.indexOf('\n');
            remaining = lineEnd < 0 ? "" : remaining.substring(lineEnd + 1).strip();
        }
        return remaining;
    }

    private static String read(String resource) {
        try (InputStream in = DeploymentDbInitializer.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Schema resource not found: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed reading " + resource, e);
        }
    }

    /**
     * The deployment database's connection settings, from the system properties this class's comment names, under
     * {@code poolName}. Shared with the one-off {@link PhotoMigration}.
     */
    static HikariConfig deploymentDatabase(String poolName) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(requiredProperty("naturalist.db.url"));
        config.setUsername(requiredProperty("naturalist.db.username"));
        config.setPassword(new FileSecretProvider(Path.of(requiredProperty("naturalist.secrets.directory")))
                .require(SecretName.of(CREDENTIAL)).value());
        config.setPoolName(poolName);
        return config;
    }

    static String requiredProperty(String name) {
        String value = System.getProperty(name);
        if (StringUtils.isBlank(value)) {
            throw new IllegalStateException("System property " + name + " must be set");
        }
        return value;
    }
}
