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
 * Runs {@code deploy/migrations/2026-12-29-add-vertebrate-clades.sql} against the clade tables in a scratch schema: it
 * adds the five clades as the seed data holds them, and refuses, changing nothing, when one of them is there.
 */
class AddVertebrateCladesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "add_vertebrate_clades_scratch";

    private static final Set<String> ADDED = Set.of("vertebrata", "reptilia", "dinosauria", "aves", "serpentes");

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-29-add-vertebrate-clades.sql");

    private static final String ROWS = "SELECT concat_ws('|', name, display_name, placement_kind, eol_node,"
            + " description_preschool, description_elementary, description_secondary, description_university) FROM clade";

    private Connection connection;

    @BeforeEach
    void cladeTablesInAScratchSchema() throws Exception {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCRATCH);
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
            statement.execute(resource("schema/clades.sql"));
        }
    }

    @Test
    void addsTheFiveClades_asTheSeedDataHoldsThem() throws Exception {
        assertThat(runTheScript()).isNull();

        List<String> expected = new ArrayList<>();
        for (JsonNode clade : new ObjectMapper().readTree(resource("clades/clades.json"))) {
            if (ADDED.contains(clade.get("name").asText())) {
                JsonNode text = clade.get("description");
                expected.add(String.join("|", clade.get("name").asText(), clade.get("displayName").asText(),
                        clade.get("placement").get("kind").asText(), clade.get("placement").get("node").asText(),
                        text.get("preschool").asText(), text.get("elementary").asText(),
                        text.get("secondary").asText(), text.get("university").asText()));
            }
        }
        assertThat(strings(ROWS)).hasSize(5).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void refusesASecondRun_andChangesNothing() throws Exception {
        assertThat(runTheScript()).isNull();
        List<String> before = strings(ROWS);

        assertThat(runTheScript()).contains("Refusing to add the vertebrate clades: aves, dinosauria, reptilia,");

        assertThat(strings(ROWS)).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void refusesWhenAnotherCladeBookmarksOneOfTheNodes() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,"
                    + " description_elementary, description_secondary, description_university)"
                    + " VALUES ('birds', 'Birds', 'ON_EOL', '695', 'a', 'b', 'c', 'd')");
        }

        assertThat(runTheScript()).contains("Refusing to add the vertebrate clades: birds");

        assertThat(strings("SELECT name FROM clade")).containsExactly("birds");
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
        try (InputStream in = AddVertebrateCladesMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
