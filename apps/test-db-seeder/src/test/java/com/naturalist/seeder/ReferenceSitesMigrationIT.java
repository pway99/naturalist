package com.naturalist.seeder;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that adds the reference sites to the hosted database
 * ({@code deploy/migrations/2026-12-23-reference-sites.sql}), run in a scratch schema that is the whole search path, so
 * nothing it names can reach the standing database's {@code public} schema; each test runs in the extension's
 * rolled-back transaction.
 */
class ReferenceSitesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "reference_sites_scratch";

    private static final String EXPECTED = "reference_sites_expected";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-23-reference-sites.sql");

    private Connection connection;

    @BeforeEach
    void emptyScratchSchema() throws SQLException {
        connection = rdbms.connection();
        execute("CREATE SCHEMA " + SCRATCH);
        execute("SET LOCAL search_path TO " + SCRATCH);
    }

    @Test
    void addsTheSeededSites() throws Exception {
        execute(script());

        List<String> expected = new ArrayList<>();
        new ObjectMapper().readTree(resource("library/reference-sites.json"))
                .forEach(site -> expected.add(site.get("id").asText() + " " + site.get("host").asText()));
        assertThat(strings("SELECT id || ' ' || host FROM reference_site"))
                .hasSize(3)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void createsTheTableOfTheSchemaFile() throws Exception {
        execute(script());
        execute("CREATE SCHEMA " + EXPECTED);
        execute("SET LOCAL search_path TO " + EXPECTED);
        execute(resource("schema/library.sql"));

        assertThat(columns(SCRATCH)).isNotEmpty().isEqualTo(columns(EXPECTED));
        assertThat(constraints(SCRATCH)).isNotEmpty().isEqualTo(constraints(EXPECTED));
    }

    @Test
    void refusesWhenTheTableExists_soARemovedSiteStaysRemoved() throws Exception {
        execute(script());
        execute("DELETE FROM reference_site WHERE host = 'eol.org'");

        Savepoint savepoint = connection.setSavepoint();
        assertThatThrownBy(() -> execute(script()))
                .hasMessageContaining("Refusing to add the reference sites");
        connection.rollback(savepoint);

        assertThat(strings("SELECT host FROM reference_site ORDER BY host"))
                .containsExactly("inaturalist.org", "wikipedia.org");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private List<String> columns(String schema) throws SQLException {
        return strings("SELECT column_name || ' ' || data_type || ' ' || coalesce(character_maximum_length::text, '-')"
                + " || ' ' || is_nullable FROM information_schema.columns WHERE table_schema = '" + schema + "'"
                + " AND table_name = 'reference_site' ORDER BY column_name");
    }

    /** Without NOT NULL, which PostgreSQL lists here from 18 on and {@link #columns} compares on every version. */
    private List<String> constraints(String schema) throws SQLException {
        return strings("SELECT conname || ' ' || pg_get_constraintdef(oid) FROM pg_constraint"
                + " WHERE conrelid = '" + schema + ".reference_site'::regclass AND contype <> 'n' ORDER BY conname");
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
        try (InputStream in = ReferenceSitesMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
