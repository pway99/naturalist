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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs {@code deploy/migrations/2026-12-29-add-vertebrates.sql} in a scratch schema holding every other domain's tables,
 * the state of a database built before the vertebrates: it gives the schema the schema files declare and the rows the
 * seeder loads, and it refuses, changing nothing, a second run or a database without the vertebrate clades.
 */
class AddVertebratesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "add_vertebrates_before";
    private static final String DECLARED = "add_vertebrates_declared";

    private static final String VERTEBRATES_VIEW =
            "UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM vertebrate_catalog_token\n";

    private static final List<String> SEEDED = List.of(
            "SELECT name, vertebrate_group, taxonomic_order, placed_in, %s FROM {vertebrate_order}",
            "SELECT f.name, o.name AS parent, f.taxonomic_family, f.placed_in, %s"
                    + " FROM {vertebrate_family} f JOIN {vertebrate_order} o ON o.id = f.order_id",
            "SELECT g.name, f.name AS parent, g.taxonomic_family, g.taxonomic_genus, %s"
                    + " FROM {vertebrate_genus} g JOIN {vertebrate_family} f ON f.id = g.family_id",
            "SELECT s.name, g.name AS parent, s.epithet, %s"
                    + " FROM {vertebrate_species} s JOIN {vertebrate_genus} g ON g.id = s.genus_id",
            "SELECT token, slug, is_slug, entity_type FROM {vertebrate_catalog_token}",
            "SELECT * FROM {vertebrate_diet}",
            "SELECT * FROM {vertebrate_diet_food}",
            "SELECT * FROM {vertebrate_activity}",
            "SELECT * FROM {vertebrate_activity_time}",
            "SELECT * FROM {bird_nesting}",
            "SELECT * FROM {reptile_venom}",
            "SELECT * FROM {reptile_birth}",
            "SELECT a.id, a.subject_domain, a.subject_rank, a.subject_name, a.note, c.name, c.kind, c.title, c.author,"
                    + " c.year, c.last_modified, c.authority_source_id, c.authority_source_display_name, c.authority_url"
                    + " FROM {citation_association} a JOIN {citation} c ON c.id = a.citation_id"
                    + " WHERE a.subject_domain = 'vertebrates'");

    private static final Path SCRIPTS = Path.of("../../deploy/migrations");

    private Connection connection;

    @BeforeEach
    void aDatabaseBuiltBeforeTheVertebrates() throws Exception {
        connection = rdbms.connection();
        execute("CREATE SCHEMA " + BEFORE);
        execute("SET LOCAL search_path TO " + BEFORE);
        for (String schema : DeploymentDbInitializer.SCHEMAS) {
            if (!schema.equals("vertebrates")) {
                execute(resource("schema/" + schema + ".sql").replace(VERTEBRATES_VIEW, ""));
            }
        }
    }

    @Test
    void givesTheSchemaTheFilesDeclare() throws Exception {
        assertThat(run("2026-12-29-add-vertebrate-clades.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrates.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrate-photos.sql")).isNull();
        assertThat(run("2026-12-31-common-names-without-locale.sql")).as("its common names lost their locale later").isNull();

        execute("CREATE SCHEMA " + DECLARED);
        execute("SET LOCAL search_path TO " + DECLARED);
        for (String schema : DeploymentDbInitializer.SCHEMAS) {
            execute(resource("schema/" + schema + ".sql"));
        }

        assertThat(describe(BEFORE)).isNotEmpty().containsExactlyInAnyOrderElementsOf(describe(DECLARED));
    }

    @Test
    void loadsTheRowsTheSeederLoads() throws Exception {
        assertThat(run("2026-12-29-add-vertebrate-clades.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrates.sql")).isNull();

        for (String rows : SEEDED) {
            List<String> seeded = rowsOf(rows, "public");
            assertThat(seeded).as(rows).isNotEmpty();
            assertThat(rowsOf(rows, BEFORE)).as(rows).containsExactlyInAnyOrderElementsOf(seeded);
        }
        assertThat(strings("SELECT count(*)::text FROM " + BEFORE + ".catalog_search_token WHERE domain = 'vertebrates'"))
                .isEqualTo(strings("SELECT count(*)::text FROM " + BEFORE + ".vertebrate_catalog_token"));
    }

    @Test
    void refusesASecondRun_andChangesNothing() throws Exception {
        assertThat(run("2026-12-29-add-vertebrate-clades.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrates.sql")).isNull();
        List<String> before = rowsOf(SEEDED.getFirst(), BEFORE);

        assertThat(run("2026-12-29-add-vertebrates.sql")).contains("Refusing to add the vertebrates: vertebrate_order");

        assertThat(rowsOf(SEEDED.getFirst(), BEFORE)).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void refusesADatabaseWithoutTheClades() throws Exception {
        assertThat(run("2026-12-29-add-vertebrates.sql"))
                .contains("run 2026-12-29-add-vertebrate-clades.sql first");

        assertThat(strings("SELECT to_regclass('" + BEFORE + ".vertebrate_order')::text")).containsExactly((String) null);
    }

    @Test
    void thePhotos_refuseADatabaseWithoutTheVertebrates_andASecondRun() throws Exception {
        assertThat(run("2026-12-29-add-vertebrate-photos.sql")).contains("run 2026-12-29-add-vertebrates.sql first");

        assertThat(run("2026-12-29-add-vertebrate-clades.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrates.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrate-photos.sql")).isNull();
        assertThat(run("2026-12-29-add-vertebrate-photos.sql")).contains("their tables already exist");
    }

    /** The script under a savepoint; the failure's message, or null when it ran. */
    private String run(String script) throws IOException, SQLException {
        String sql = Files.readString(SCRIPTS.resolve(script), StandardCharsets.UTF_8);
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

    /** Every column, constraint, index and view of {@code schema}, with the schema's own name taken out. */
    private List<String> describe(String schema) throws SQLException {
        return strings("""
                SELECT replace(line, '%1$s.', '') FROM (
                    SELECT concat_ws(' ', table_name, column_name, data_type, character_maximum_length, is_nullable) AS line
                    FROM information_schema.columns WHERE table_schema = '%1$s'
                    UNION ALL
                    SELECT concat_ws(' ', conrelid::regclass, conname, pg_get_constraintdef(oid))
                    FROM pg_constraint WHERE connamespace = '%1$s'::regnamespace
                    UNION ALL
                    SELECT indexdef FROM pg_indexes WHERE schemaname = '%1$s'
                    UNION ALL
                    SELECT concat_ws(' ', viewname, definition) FROM pg_views WHERE schemaname = '%1$s'
                ) described""".formatted(schema));
    }

    /** The rows {@code query} reads from {@code schema}, each as one text. */
    private List<String> rowsOf(String query, String schema) throws SQLException {
        String alias = query.contains("AS parent") ? query.substring(7, 8) + "." : "";
        String columns = Stream.of("description_preschool", "description_elementary", "description_secondary",
                "description_university", "eol_page_id")
                .map(column -> alias + column)
                .collect(Collectors.joining(", "));
        String from = query.replace("%s", columns).replaceAll("\\{(\\w+)}", schema + ".$1");
        return strings("SELECT rows::text FROM (" + from + ") rows");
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
        try (InputStream in = AddVertebratesMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
