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
 * The one-off script that adds the pending identifications
 * ({@code deploy/migrations/2026-12-17-add-pending-identification.sql}), run in a scratch schema that is the whole
 * search path, so nothing it names can reach the standing database's {@code public} schema; it must leave the table,
 * its columns, constraints and indexes as {@code ecology.sql} defines them. Everything runs in the extension's
 * rolled-back transaction, so the scratch schemas never outlive the test.
 */
class PendingIdentificationMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "pending_identification_scratch";

    private static final String EXPECTED = "pending_identification_expected";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-17-add-pending-identification.sql");

    private Connection connection;

    @BeforeEach
    void emptyScratchSchema() throws SQLException {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCRATCH);
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
        }
    }

    @Test
    void createsTheTableItsConstraintsAndIndexes_asEcologySqlDefinesThem() throws Exception {
        runTheScript();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED);
            statement.execute("SET LOCAL search_path TO " + EXPECTED);
            for (String ddl : resource("schema/ecology.sql").split(";")) {
                if (!ddl.isBlank()) {
                    statement.execute(ddl);
                }
            }
        }

        assertThat(columns(SCRATCH)).hasSize(23).isEqualTo(columns(EXPECTED));
        assertThat(constraints(SCRATCH)).hasSize(6).isEqualTo(constraints(EXPECTED));
        assertThat(indexes(SCRATCH)).hasSize(3).isEqualTo(indexes(EXPECTED));
    }

    @Test
    void createsOnlyThatTable() throws Exception {
        runTheScript();

        assertThat(strings("SELECT table_name FROM information_schema.tables WHERE table_schema = '" + SCRATCH + "'"))
                .containsExactly("pending_identification");
        assertThat(strings("SELECT count(*)::text FROM pending_identification")).containsExactly("0");
    }

    @Test
    void refusesWhenTheTableExists_andChangesNothing() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE pending_identification (id UUID PRIMARY KEY)");
            statement.execute("INSERT INTO pending_identification (id) VALUES ('026ec000-0001-7000-8000-ec0600000001')");
        }

        assertThatThrownBy(this::runTheScriptRecoveringFromRefusal)
                .hasMessageContaining("Refusing to add the pending identifications");

        assertThat(strings("SELECT column_name FROM information_schema.columns WHERE table_schema = '" + SCRATCH + "'"))
                .containsExactly("id");
        assertThat(strings("SELECT id::text FROM pending_identification"))
                .containsExactly("026ec000-0001-7000-8000-ec0600000001");
    }

    @Test
    void isOneDoBlock_andDropsNothing() throws IOException {
        List<String> parts = Arrays.stream(script().split("\\$pending\\$")).map(String::strip).toList();

        assertThat(parts).hasSize(3);
        assertThat(script().toUpperCase(Locale.ROOT)).doesNotContain("DROP ");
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

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private List<String> columns(String schema) throws SQLException {
        return strings("SELECT column_name || ' ' || data_type || ' ' || coalesce(character_maximum_length::text, '-')"
                + " || ' ' || is_nullable FROM information_schema.columns WHERE table_schema = '" + schema + "'"
                + " AND table_name = 'pending_identification' ORDER BY column_name");
    }

    /** Without NOT NULL, which PostgreSQL lists here from 18 on and {@link #columns} compares on every version. */
    private List<String> constraints(String schema) throws SQLException {
        return strings("SELECT conname || ' ' || pg_get_constraintdef(oid) FROM pg_constraint"
                + " WHERE conrelid = '" + schema + ".pending_identification'::regclass AND contype <> 'n' ORDER BY conname");
    }

    private List<String> indexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes"
                + " WHERE schemaname = '" + schema + "' AND tablename = 'pending_identification' ORDER BY 1");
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
        try (InputStream in = PendingIdentificationMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
