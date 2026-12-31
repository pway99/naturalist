package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one-off script that adds the EOL traits to the hosted database ({@code deploy/migrations/2026-12-10-add-eol-traits.sql}),
 * run on the standing database with its seeded {@code eol_traits} renamed out of the way, so the database is one
 * built before the traits. Everything runs in the extension's rolled-back transaction: the rename, the script and
 * the schema it creates never outlive the test. The script's own {@code BEGIN} and {@code COMMIT} are left out, so
 * the test's transaction stands in for the script's.
 */
class AddEolTraitsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String HELD_ASIDE = "eol_traits_held_aside";

    private static final String EXPECTED = "add_eol_traits_expected";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-10-add-eol-traits.sql");

    private Connection connection;

    @BeforeEach
    void databaseWithoutTheTraits() throws SQLException {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER SCHEMA " + EolTraitsSeeding.SCHEMA + " RENAME TO " + HELD_ASIDE);
        }
    }

    @Test
    void addsTheSchema_andDbInitFindsNoDrift() throws Exception {
        assertThat(DeploymentDbInitializer.drift(connection)).isNotEmpty();

        runTheScript();

        assertThat(DeploymentDbInitializer.drift(connection)).isEmpty();
        assertThat(strings("SELECT count(*) FROM eol_traits.trait")).containsExactly("0");
    }

    /** The index on the page a trait names came later, in a script of its own, so both scripts make the schema file. */
    @Test
    void createsTheTablesAndIndexesOfTheSchemaFile_withTheObjectIndexScript() throws Exception {
        runTheScript();
        try (Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(EolTraitObjectIndexMigrationIT.SCRIPT, StandardCharsets.UTF_8));
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED);
            statement.execute("SET LOCAL search_path TO " + EXPECTED);
            statement.execute(resource(EolTraitsSeeding.DDL));
        }

        assertThat(columns(EolTraitsSeeding.SCHEMA)).isNotEmpty().isEqualTo(columns(EXPECTED));
        assertThat(indexes(EolTraitsSeeding.SCHEMA)).isNotEmpty().isEqualTo(indexes(EXPECTED));
        assertThat(constraints(EolTraitsSeeding.SCHEMA)).isNotEmpty().isEqualTo(constraints(EXPECTED));
    }

    @Test
    void runTwice_isANoOp() throws Exception {
        runTheScript();
        List<String> columns = columns(EolTraitsSeeding.SCHEMA);
        List<String> indexes = indexes(EolTraitsSeeding.SCHEMA);

        runTheScript();

        assertThat(columns(EolTraitsSeeding.SCHEMA)).isEqualTo(columns);
        assertThat(indexes(EolTraitsSeeding.SCHEMA)).isEqualTo(indexes);
        assertThat(DeploymentDbInitializer.drift(connection)).isEmpty();
    }

    @Test
    void isOneTransaction_andDropsNothing() throws IOException {
        List<String> statements = Arrays.stream(script().split(";")).map(AddEolTraitsMigrationIT::withoutComments)
                .filter(statement -> !statement.isBlank()).toList();

        assertThat(statements.getFirst()).isEqualTo("BEGIN");
        assertThat(statements.getLast()).isEqualTo("COMMIT");
        assertThat(statements).noneMatch(statement -> statement.toUpperCase(Locale.ROOT).contains("DROP "));
    }

    /** Runs the script without its BEGIN and COMMIT, inside the test's transaction. */
    private void runTheScript() throws IOException, SQLException {
        String body = script().lines()
                .filter(line -> !line.equals("BEGIN;") && !line.equals("COMMIT;"))
                .reduce("", (all, line) -> all + line + "\n");
        try (Statement statement = connection.createStatement()) {
            statement.execute(body);
        }
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private static String withoutComments(String statement) {
        return statement.lines().filter(line -> !line.strip().startsWith("--"))
                .reduce("", (all, line) -> all + line + "\n").strip();
    }

    private List<String> columns(String schema) throws SQLException {
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + schema + "' ORDER BY 1");
    }

    private List<String> indexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes"
                + " WHERE schemaname = '" + schema + "' ORDER BY 1");
    }

    private List<String> constraints(String schema) throws SQLException {
        return strings("SELECT r.relname || ' ' || replace(pg_get_constraintdef(c.oid), '" + schema + ".', '')"
                + " FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace JOIN pg_class r ON r.oid = c.conrelid"
                + " WHERE n.nspname = '" + schema + "' ORDER BY 1");
    }

    private List<String> strings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = AddEolTraitsMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
