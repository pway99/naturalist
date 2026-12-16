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
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that gives zones an owner ({@code deploy/migrations/2026-12-15-zone-ownership.sql}), run in a
 * scratch schema built from the zone DDL as it was before ownership ({@code zone-ownership-before.sql}, with a
 * {@code naturalist} table), holding a few zones. The script is run as psql runs it, with {@code :'owner'} replaced by a
 * quoted literal. Everything runs in the extension's rolled-back transaction, so the schema, the rows and the script's
 * changes never outlive the test.
 */
class ZoneOwnershipMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "zone_ownership_before";

    private static final String AFTER = "zone_ownership_after";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-15-zone-ownership.sql");

    private static final String OWNER = "test-owner";

    private Connection connection;

    @BeforeEach
    void databaseBeforeOwnership() throws Exception {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + BEFORE);
            statement.execute("SET LOCAL search_path TO " + BEFORE);
            for (String ddl : withoutDrops(resource("zone-ownership-before.sql"))) {
                statement.execute(ddl);
            }
            statement.execute("INSERT INTO naturalist (name, account_name, public_handle, given_name, role, stage)"
                    + " VALUES ('" + OWNER + "', 'test-account', 'test-handle', 'Test', 'ADMIN', 'EXPERIENCED')");
            statement.execute("INSERT INTO zone_info (zone_id, title, type) VALUES"
                    + " ('019b1beb-d900-7886-8348-4914a9e51501', 'Backyard', 'GARDEN'),"
                    + " ('019b1beb-d901-7ad3-b8dc-75b4353ceaf1', 'Box 1', 'GARDEN'),"
                    + " ('019b1beb-d902-7000-8000-000000000001', 'Front meadow', 'MEADOW')");
        }
    }

    @Test
    void givesEveryZoneTheOwner_sharedWithEveryone() throws Exception {
        runTheScript(OWNER);

        assertThat(strings("SELECT name || ' ' || owner_name || ' ' || sharing FROM zone_info ORDER BY name"))
                .containsExactly("Backyard " + OWNER + " EVERYONE", "Box 1 " + OWNER + " EVERYONE",
                        "Front meadow " + OWNER + " EVERYONE");
    }

    @Test
    void refusesWithoutAnOwner() throws Exception {
        List<String> snapshot = snapshot();

        assertThatThrownBy(() -> runTheScriptRecoveringFromRefusal("")).hasMessageContaining("pass the owner");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void refusesAnOwnerWhoIsNotANaturalist() throws Exception {
        List<String> snapshot = snapshot();

        assertThatThrownBy(() -> runTheScriptRecoveringFromRefusal("not-a-naturalist"))
                .hasMessageContaining("'not-a-naturalist' is not a naturalist");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void refusesWhenRunTwice() throws Exception {
        runTheScript(OWNER);
        List<String> snapshot = snapshot();

        assertThatThrownBy(() -> runTheScriptRecoveringFromRefusal(OWNER))
                .hasMessageContaining("zone_info.owner_name already exists");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void passesTheDriftCheck() throws Exception {
        runTheScript(OWNER);
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + AFTER);
            statement.execute("SET LOCAL search_path TO " + AFTER);
            // the zone schema right after this migration, pinned (zone-ownership-after.sql), not today's: a later column
            // is checked by its own migration's test; naturalists is today's on both sides
            for (String file : List.of("zone-ownership-after.sql", "schema/naturalists.sql")) {
                for (String ddl : withoutDrops(resource(file))) {
                    statement.execute(ddl);
                }
            }
        }

        assertThat(columns(BEFORE)).isNotEmpty().isEqualTo(columns(AFTER));
        assertThat(indexes(BEFORE)).isNotEmpty().isEqualTo(indexes(AFTER));
        assertThat(constraints(BEFORE)).isNotEmpty().isEqualTo(constraints(AFTER));
    }

    @Test
    void isOneDoBlock_andDropsNoTable() throws IOException {
        List<String> parts = Arrays.stream(script().split("\\$owner\\$")).map(String::strip).toList();

        assertThat(parts).hasSize(3);
        assertThat(script().toUpperCase(Locale.ROOT)).doesNotContain("DROP TABLE");
    }

    /** Runs the script as psql would, with {@code :'owner'} replaced by the quoted owner. */
    private void runTheScript(String owner) throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(script().replace(":'owner'", "'" + owner + "'"));
        }
    }

    /** A refused run aborts the test's transaction, so it runs under a savepoint that is rolled back before the failure is rethrown. */
    private void runTheScriptRecoveringFromRefusal(String owner) throws IOException, SQLException {
        Savepoint savepoint = connection.setSavepoint();
        try {
            runTheScript(owner);
        } catch (SQLException refused) {
            connection.rollback(savepoint);
            throw refused;
        }
    }

    private List<String> snapshot() throws SQLException {
        List<String> snapshot = new ArrayList<>(columns(BEFORE));
        snapshot.addAll(indexes(BEFORE));
        snapshot.addAll(constraints(BEFORE));
        snapshot.addAll(strings("SELECT 'zone_info ' || z::text FROM zone_info z ORDER BY 1"));
        return snapshot;
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    /** Splits on {@code ;} as the schema applier does, and leaves out every {@code DROP}. */
    private static List<String> withoutDrops(String sql) {
        return Arrays.stream(sql.split(";")).filter(statement -> !statement.isBlank())
                .filter(statement -> !withoutComments(statement).toUpperCase(Locale.ROOT).startsWith("DROP "))
                .toList();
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
        return strings("SELECT r.relname || ' ' || c.conname || ' ' || replace(pg_get_constraintdef(c.oid), '" + schema + ".', '')"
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
        try (InputStream in = ZoneOwnershipMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
