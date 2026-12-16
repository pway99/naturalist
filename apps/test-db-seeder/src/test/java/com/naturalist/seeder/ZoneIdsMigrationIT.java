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
 * The one-off script that gives zones ids ({@code deploy/migrations/2026-12-14-zone-ids.sql}), run in a scratch schema
 * built from the zone, ecology, garden, soil and sensors DDL as it was before ids ({@code zone-ids-before.sql}), holding
 * a few rows, followed by the ownership script ({@code 2026-12-15-zone-ownership.sql}) for the drift check, which compares
 * with the schemas as they stood right after both ({@code zone-ids-after.sql}, pinned to that date, so a later column is
 * checked by its own migration rather than here). Everything
 * runs in the extension's rolled-back transaction, so the schema, the rows and the script's changes never outlive the
 * test.
 */
class ZoneIdsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "zone_ids_before";

    private static final String AFTER = "zone_ids_after";

    private static final List<String> SCHEMA_FILES = List.of("zone", "ecology", "garden", "soil", "sensors");

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-14-zone-ids.sql");

    private static final Path OWNER_SCRIPT = Path.of("../../deploy/migrations/2026-12-15-zone-ownership.sql");

    private static final String BACKYARD_ID = "019b1beb-d900-7886-8348-4914a9e51501";

    private static final String BOX_1_ID = "019b1beb-d901-7ad3-b8dc-75b4353ceaf1";

    private Connection connection;

    @BeforeEach
    void databaseBeforeZoneIds() throws Exception {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + BEFORE);
            statement.execute("SET LOCAL search_path TO " + BEFORE);
            for (String ddl : withoutDrops(resource("zone-ids-before.sql"))) {
                statement.execute(ddl);
            }
            statement.execute("INSERT INTO zone_info (name, type) VALUES ('backyard', 'GARDEN'), ('box-1', 'GARDEN'),"
                    + " ('front-meadow', 'MEADOW')");
            statement.execute("INSERT INTO sighting (id, observed_by, observed_on, zone_name, sub_zone_name)"
                    + " VALUES ('019b1beb-0000-7000-8000-000000000001', 'pat', now(), 'backyard', 'bed-a'),"
                    + " ('019b1beb-0000-7000-8000-000000000002', 'pat', now(), NULL, NULL)");
            statement.execute("INSERT INTO planting (id, zone_name, planted_date)"
                    + " VALUES ('019b1beb-0000-7000-8000-000000000003', 'box-1', DATE '2026-05-01')");
            statement.execute("INSERT INTO soil_profile_info (name, zone_name) VALUES ('backyard-soil', 'backyard')");
        }
    }

    @Test
    void migratesBackyardToItsFixedIdAndTitle() throws Exception {
        runTheScript();

        assertThat(strings("SELECT zone_id || ' ' || title FROM zone_info WHERE title = 'Backyard'"))
                .containsExactly(BACKYARD_ID + " Backyard");
        assertThat(strings("SELECT zone_id || ' ' || title FROM zone_info WHERE title = 'Box 1'"))
                .containsExactly(BOX_1_ID + " Box 1");
        assertThat(strings("SELECT zone_id::text FROM sighting WHERE sub_zone_name = 'bed-a'"))
                .containsExactly(BACKYARD_ID);
        assertThat(strings("SELECT count(*) FROM sighting WHERE zone_id IS NULL")).containsExactly("1");
        assertThat(strings("SELECT zone_id::text FROM planting")).containsExactly(BOX_1_ID);
        assertThat(strings("SELECT zone_id::text FROM soil_profile_info")).containsExactly(BACKYARD_ID);
    }

    @Test
    void givesAnyOtherZoneAVersion7Id() throws Exception {
        runTheScript();

        assertThat(strings("SELECT title || ' ' || (get_byte(uuid_send(zone_id), 6) >> 4) || ' '"
                + " || (get_byte(uuid_send(zone_id), 8) >> 6) FROM zone_info WHERE title = 'Front meadow'"))
                .containsExactly("Front meadow 7 2");
    }

    @Test
    void refusesWhenRunTwice() throws Exception {
        runTheScript();
        List<String> snapshot = snapshot();

        assertThatThrownBy(this::runTheScriptRecoveringFromRefusal)
                .hasMessageContaining("zone_info.zone_id already exists");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void refusesAnUnknownZoneName() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO planting (id, zone_name, planted_date)"
                    + " VALUES ('019b1beb-0000-7000-8000-000000000004', 'nowhere', DATE '2026-05-02')");
        }
        List<String> snapshot = snapshot();

        assertThatThrownBy(this::runTheScriptRecoveringFromRefusal)
                .hasMessageContaining("planting: 'nowhere'");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void passesTheDriftCheck() throws Exception {
        runTheScript();
        try (Statement statement = connection.createStatement()) {
            for (String ddl : withoutDrops(resource("schema/naturalists.sql"))) {
                statement.execute(ddl);
            }
            statement.execute("INSERT INTO naturalist (name, account_name, public_handle, given_name, role, stage)"
                    + " VALUES ('test-owner', 'test-account', 'test-handle', 'Test', 'ADMIN', 'EXPERIENCED')");
            statement.execute(Files.readString(OWNER_SCRIPT, StandardCharsets.UTF_8).replace(":'owner'", "'test-owner'"));
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + AFTER);
            statement.execute("SET LOCAL search_path TO " + AFTER);
            // the schemas right after these migrations, pinned (zone-ids-after.sql), not today's: a later column is
            // checked by its own migration's test; naturalists is today's on both sides
            for (String file : List.of("zone-ids-after.sql", "schema/naturalists.sql")) {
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
    void isOneStatement_andDropsNoTable() throws IOException {
        List<String> statements = Arrays.stream(script().split("\\$zoneids\\$")).map(String::strip).toList();

        assertThat(statements).hasSize(3);
        assertThat(script().toUpperCase(Locale.ROOT)).doesNotContain("DROP TABLE");
    }

    private void runTheScript() throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(script());
        }
    }

    /** A refused run aborts the test's transaction, so it runs under a savepoint that is rolled back before the failure is rethrown. */
    private void runTheScriptRecoveringFromRefusal() throws IOException, SQLException {
        Savepoint savepoint = connection.setSavepoint();
        try {
            runTheScript();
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
        snapshot.addAll(strings("SELECT 'sighting ' || s::text FROM sighting s ORDER BY 1"));
        snapshot.addAll(strings("SELECT 'planting ' || p::text FROM planting p ORDER BY 1"));
        snapshot.addAll(strings("SELECT 'soil ' || s::text FROM soil_profile_info s ORDER BY 1"));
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
        try (InputStream in = ZoneIdsMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
