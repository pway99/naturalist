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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs {@code deploy/migrations/2026-12-31-common-names-without-locale.sql} in a scratch schema whose common name tables
 * still hold a locale: it gives them the shape the schema files declare and keeps every name, a second run changes
 * nothing, and it refuses a name that is not in English.
 */
class CommonNamesWithoutLocaleMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "common_names_before";
    private static final String DECLARED = "common_names_declared";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-31-common-names-without-locale.sql");

    private Connection connection;

    @BeforeEach
    void commonNamesWithALocale() throws Exception {
        connection = rdbms.connection();
        execute("CREATE SCHEMA " + BEFORE);
        execute("SET LOCAL search_path TO " + BEFORE);
        for (String schema : DeploymentDbInitializer.SCHEMAS) {
            execute(withLocale(resource("schema/" + schema + ".sql")));
        }
        execute("INSERT INTO insect_order (name, taxonomic_order, description_preschool, description_elementary,"
                + " description_secondary, description_university) VALUES ('lepidoptera', 'Lepidoptera', 'a', 'b', 'c', 'd')");
        name("butterflies", "en");
        name("moths", "en");
    }

    @Test
    void givesTheTablesTheFilesDeclare_andKeepsTheNames() throws Exception {
        assertThat(localeColumns()).hasSize(16);

        assertThat(run()).isNull();

        execute("CREATE SCHEMA " + DECLARED);
        execute("SET LOCAL search_path TO " + DECLARED);
        for (String schema : DeploymentDbInitializer.SCHEMAS) {
            execute(resource("schema/" + schema + ".sql"));
        }
        assertThat(describe(BEFORE)).isNotEmpty().containsExactlyInAnyOrderElementsOf(describe(DECLARED));
        assertThat(names()).containsExactly("butterflies", "moths");
    }

    @Test
    void aSecondRunChangesNothing() throws Exception {
        assertThat(run()).isNull();
        List<String> after = describe(BEFORE);

        assertThat(run()).isNull();

        assertThat(describe(BEFORE)).isEqualTo(after);
        assertThat(names()).containsExactly("butterflies", "moths");
    }

    @Test
    void refusesANameThatIsNotInEnglish_andChangesNothing() throws Exception {
        name("mariposas", "es");

        assertThat(run()).contains("insect_order_common_name holds 1 not in English");

        assertThat(localeColumns()).hasSize(16);
        assertThat(names()).containsExactly("butterflies", "mariposas", "moths");
    }

    /** A schema file with its common name tables as they stood before the script. */
    private static String withLocale(String schema) {
        return schema.replaceAll("( +label +VARCHAR\\(128\\) +NOT NULL,\\n)( +PRIMARY KEY \\(\\w+, label)\\)",
                "$1    locale VARCHAR(35) NOT NULL,\n$2, locale)");
    }

    private void name(String label, String locale) throws SQLException {
        execute("INSERT INTO insect_order_common_name (order_id, label, locale) SELECT id, '" + label + "', '" + locale
                + "' FROM insect_order");
    }

    private List<String> names() throws SQLException {
        return strings("SELECT label FROM " + BEFORE + ".insect_order_common_name ORDER BY label");
    }

    private List<String> localeColumns() throws SQLException {
        return strings("SELECT table_name FROM information_schema.columns WHERE table_schema = '" + BEFORE
                + "' AND table_name LIKE '%common_name' AND column_name = 'locale'");
    }

    /** The script under a savepoint; the failure's message, or null when it ran. */
    private String run() throws IOException, SQLException {
        String sql = Files.readString(SCRIPT, StandardCharsets.UTF_8);
        Savepoint savepoint = connection.setSavepoint();
        try {
            execute(sql);
        } catch (SQLException failure) {
            connection.rollback(savepoint);
            return failure.getMessage();
        }
        connection.releaseSavepoint(savepoint);
        return null;
    }

    /** Every column, constraint and index of the common name tables of {@code schema}, without the schema's own name. */
    private List<String> describe(String schema) throws SQLException {
        return strings("""
                SELECT replace(line, '%1$s.', '') AS described FROM (
                    SELECT concat_ws(' ', table_name, column_name, data_type, character_maximum_length, is_nullable) AS line
                    FROM information_schema.columns
                    WHERE table_schema = '%1$s' AND table_name LIKE '%%common_name'
                    UNION ALL
                    SELECT concat_ws(' ', conrelid::regclass, conname, pg_get_constraintdef(oid))
                    FROM pg_constraint
                    WHERE connamespace = '%1$s'::regnamespace AND conrelid::regclass::text LIKE '%%common_name'
                    UNION ALL
                    SELECT indexdef FROM pg_indexes WHERE schemaname = '%1$s' AND tablename LIKE '%%common_name'
                ) lines ORDER BY described""".formatted(schema));
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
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
        try (InputStream in = CommonNamesWithoutLocaleMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
