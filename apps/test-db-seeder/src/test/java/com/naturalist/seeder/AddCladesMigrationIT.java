package com.naturalist.seeder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one-off script that adds the clades to the hosted database ({@code deploy/migrations/2026-12-08-add-clades.sql}),
 * run in a scratch schema that is the whole search path, so nothing it names can reach the standing database's
 * {@code public} schema; each test runs in the extension's rolled-back transaction, so the scratch schemas never
 * outlive it.
 */
class AddCladesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "add_clades_scratch";

    private static final String EXPECTED = "add_clades_expected";

    private static final Set<String> ADDED_LATER = Set.of("vertebrata", "reptilia", "dinosauria", "aves", "serpentes");

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-08-add-clades.sql");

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
    void addsTheCuratedCladesTheirBoundariesAndReferences() throws Exception {
        assertThat(runTheScript()).isNull();

        JsonNode clades = json("clades/clades.json");
        List<String> expectedClades = new ArrayList<>();
        List<String> expectedBoundaries = new ArrayList<>();
        for (JsonNode clade : clades) {
            // added later, by 2026-12-29-add-vertebrate-clades.sql
            if (ADDED_LATER.contains(clade.get("name").asText())) {
                continue;
            }
            JsonNode placement = clade.get("placement");
            boolean onEol = placement.get("kind").asText().equals("ON_EOL");
            expectedClades.add(clade.get("name").asText() + " " + clade.get("displayName").asText() + " "
                    + placement.get("kind").asText() + " " + placement.get(onEol ? "node" : "upper").asText() + " "
                    + clade.get("description").get("university").asText());
            if (!onEol) {
                placement.get("lower").forEach(node -> expectedBoundaries.add(clade.get("name").asText() + " " + node.asText()));
            }
        }
        List<String> expectedReferences = new ArrayList<>();
        json("clades/clade-references.json").forEach(reference -> expectedReferences.add(reference.get("id").asText()
                + " " + reference.get("clade").asText() + " " + reference.get("citation").asText()));

        assertThat(strings("SELECT name || ' ' || display_name || ' ' || placement_kind || ' ' || eol_node || ' '"
                + " || description_university FROM clade")).hasSize(32).containsExactlyInAnyOrderElementsOf(expectedClades);
        assertThat(strings("SELECT c.name || ' ' || b.eol_node FROM clade_lower_boundary b JOIN clade c ON b.clade_id = c.id"))
                .containsExactlyInAnyOrderElementsOf(expectedBoundaries);
        assertThat(strings("SELECT r.id || ' ' || c.name || ' ' || r.citation_name FROM clade_reference r"
                + " JOIN clade c ON r.clade_id = c.id")).hasSize(10).containsExactlyInAnyOrderElementsOf(expectedReferences);
    }

    @Test
    void createsTheTablesAndIndexesOfTheSchemaFile() throws Exception {
        assertThat(runTheScript()).isNull();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED);
            statement.execute("SET LOCAL search_path TO " + EXPECTED);
            statement.execute(resource("schema/clades.sql"));
        }

        assertThat(columns(SCRATCH)).isNotEmpty().isEqualTo(columns(EXPECTED));
        assertThat(indexes(SCRATCH)).isNotEmpty().isEqualTo(indexes(EXPECTED));
    }

    @Test
    void refusesWhenACladeTableExists_andChangesNothing() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE clade_reference (id UUID PRIMARY KEY)");
        }

        String failure = runTheScript();

        assertThat(failure).contains("Refusing to add the clades: clade_reference");
        assertThat(strings("SELECT table_name FROM information_schema.tables WHERE table_schema = '" + SCRATCH + "'"))
                .containsExactly("clade_reference");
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
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + schema + "' ORDER BY 1");
    }

    private List<String> indexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes"
                + " WHERE schemaname = '" + schema + "' ORDER BY 1");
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

    private static JsonNode json(String resource) throws IOException {
        try (InputStream in = AddCladesMigrationIT.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            return new ObjectMapper().readTree(in);
        }
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = AddCladesMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
