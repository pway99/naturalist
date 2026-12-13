package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one-off script that adds the life-stage compounds to the hosted database
 * ({@code deploy/migrations/2026-12-13-add-life-stage-chemistry-compounds.sql}), run in a scratch schema that is the
 * whole search path, so nothing it names can reach the standing database's {@code public} schema; each test runs in
 * the extension's rolled-back transaction, so the scratch schemas never outlive it.
 */
class AddLifeStageCompoundsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "add_stage_compounds_scratch";

    private static final String EXPECTED = "add_stage_compounds_expected";

    private static final String TABLE = "insect_life_stage_chemistry_compound";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-13-add-life-stage-chemistry-compounds.sql");

    private Connection connection;

    /** A scratch schema holding only the stages the script joins to, and one it must leave alone. */
    @BeforeEach
    void scratchSchemaWithStages() throws SQLException {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCRATCH);
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
            statement.execute("CREATE TABLE insect_life_stage ("
                    + " id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, name VARCHAR(80) NOT NULL UNIQUE)");
            statement.execute("INSERT INTO insect_life_stage (name) VALUES ('battus-philenor-egg'),"
                    + " ('battus-philenor-larva'), ('battus-philenor-pupa'), ('battus-philenor-adult'),"
                    + " ('danaus-plexippus-larva')");
        }
    }

    @Test
    void addsBothAristolochicAcidsToEachSwallowtailStage() throws Exception {
        assertThat(runTheScript()).isNull();

        List<String> expected = new ArrayList<>();
        for (String stage : List.of("egg", "larva", "pupa", "adult")) {
            expected.add("battus-philenor-" + stage + " 0 aristolochic-acid-i");
            expected.add("battus-philenor-" + stage + " 1 aristolochic-acid-ii");
        }
        assertThat(strings("SELECT ls.name || ' ' || c.ordinal || ' ' || c.compound_name FROM " + TABLE + " c"
                + " JOIN insect_life_stage ls ON ls.id = c.life_stage_id"))
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void createsTheTableOfTheSchemaFile() throws Exception {
        assertThat(runTheScript()).isNull();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED);
            statement.execute("SET LOCAL search_path TO " + EXPECTED);
            statement.execute(resource("schema/insects.sql"));
        }

        assertThat(columns(SCRATCH)).isNotEmpty().isEqualTo(columns(EXPECTED));
        assertThat(indexes(SCRATCH)).isNotEmpty().isEqualTo(indexes(EXPECTED));
    }

    @Test
    void refusesWhenTheTableExists_andChangesNothing() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + TABLE + " (life_stage_id BIGINT)");
        }

        String failure = runTheScript();

        assertThat(failure).contains("Refusing to add the life-stage compounds");
        assertThat(strings("SELECT count(*)::text FROM " + TABLE)).containsExactly("0");
    }

    /** Runs the script under a savepoint; the failure's message, or null when it ran. */
    private String runTheScript() throws SQLException {
        String script;
        try {
            script = Files.readString(SCRIPT, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Savepoint savepoint = connection.setSavepoint();
        try (Statement statement = connection.createStatement()) {
            statement.execute(script);
        } catch (SQLException failure) {
            connection.rollback(savepoint);
            return failure.getMessage();
        }
        connection.releaseSavepoint(savepoint);
        return null;
    }

    private List<String> columns(String schema) throws SQLException {
        return strings("SELECT column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + schema + "'"
                + " AND table_name = '" + TABLE + "' ORDER BY 1");
    }

    private List<String> indexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes"
                + " WHERE schemaname = '" + schema + "' AND tablename = '" + TABLE + "' ORDER BY 1");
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
        try (InputStream in = AddLifeStageCompoundsMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
