package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that brings a running database's catalogue text up to the catalogue files
 * ({@code deploy/migrations/2026-12-30-catalogue-place-names.sql}). The script knows an old text only by its md5, so
 * these tests put their own made-up cells in place of its list and run the rest of it as it stands; the last two run
 * its real list. Everything runs in the extension's rolled-back transaction, so no change outlives the test.
 */
class CataloguePlaceNamesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-30-catalogue-place-names.sql");

    /** The script's list, between the two comments that mark it. */
    private static final Pattern CELLS = Pattern.compile("(?<=-- cells\\n).*?(?=\\n *-- end of cells)", Pattern.DOTALL);

    private static final String OLD = "Seen by the made-up mill.";
    private static final String NEW = "Seen in the garden: it's common.";
    private static final String EDITED = "Somebody's own words.";

    private Connection connection;

    @BeforeEach
    void connect() {
        connection = rdbms.connection();
    }

    @Test
    void givesACellWithTheOldTextTheNewOne() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", OLD);

        List<String> notices = run(cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW));

        assertThat(held("insect_species", "sighting_notes", "battus-philenor")).isEqualTo(NEW);
        assertThat(notices).containsExactly("1 cells updated, 0 left as edited, 0 already right, 0 with no row");
    }

    @Test
    void leavesAnEditedCellAloneAndNamesIt() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", EDITED);

        List<String> notices = run(cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW));

        assertThat(held("insect_species", "sighting_notes", "battus-philenor")).isEqualTo(EDITED);
        assertThat(notices).containsExactly("left as edited: insect_species battus-philenor, sighting_notes",
                "0 cells updated, 1 left as edited, 0 already right, 0 with no row");
    }

    @Test
    void leavesAnEmptiedCellAloneAndNamesIt() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", null);

        List<String> notices = run(cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW));

        assertThat(held("insect_species", "sighting_notes", "battus-philenor")).isNull();
        assertThat(notices).contains("left as edited: insect_species battus-philenor, sighting_notes");
    }

    @Test
    void leavesAnUnlistedColumnAndAnUnlistedRowAlone() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", OLD);
        hold("insect_species", "beneficial_significance", "battus-philenor", OLD);
        hold("insect_species", "sighting_notes", "vanessa-cardui", OLD);

        run(cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW));

        assertThat(held("insect_species", "beneficial_significance", "battus-philenor")).isEqualTo(OLD);
        assertThat(held("insect_species", "sighting_notes", "vanessa-cardui")).isEqualTo(OLD);
    }

    @Test
    void namesARowTheDatabaseDoesNotHold() throws Exception {
        List<String> notices = run(cell("insect_species", "no-such-species", "sighting_notes", OLD, NEW));

        assertThat(notices).containsExactly("no such row: insect_species no-such-species, sighting_notes",
                "0 cells updated, 0 left as edited, 0 already right, 1 with no row");
    }

    @Test
    void renamesALineageAndThenChangesItsText() throws Exception {
        execute("UPDATE seed_lineage SET name = 'thai-basil-made-up-mill', notes = '" + OLD + "'"
                + " WHERE name = 'thai-basil-garden-saved'");

        List<String> notices = run(
                cell("seed_lineage", "thai-basil-garden-saved", "name", "thai-basil-made-up-mill", "thai-basil-garden-saved")
                        + ",\n" + cell("seed_lineage", "thai-basil-garden-saved", "notes", OLD, NEW));

        assertThat(held("seed_lineage", "notes", "thai-basil-garden-saved")).isEqualTo(NEW);
        assertThat(notices).containsExactly("2 cells updated, 0 left as edited, 0 already right, 0 with no row");
    }

    @Test
    void renamesAPropertyAndThenChangesItsValue() throws Exception {
        execute("UPDATE product_property SET property_key = 'millSource', property_value = '" + OLD + "'"
                + " WHERE property_key = 'gardenSource'");

        List<String> notices = run(
                cell("product_property", "lime/gardenSource", "property_key", "millSource", "gardenSource")
                        + ",\n" + cell("product_property", "lime/gardenSource", "property_value", OLD, NEW));

        assertThat(only("SELECT property_value FROM product_property WHERE property_key = 'gardenSource'")).isEqualTo(NEW);
        assertThat(only("SELECT count(*) FROM product_property WHERE property_key = 'millSource'")).isEqualTo("0");
        assertThat(notices).containsExactly("2 cells updated, 0 left as edited, 0 already right, 0 with no row");
    }

    @Test
    void leavesAnOldKeyAloneWhereTheNewOneIsTaken() throws Exception {
        execute("INSERT INTO product_property SELECT product_id, 'millSource', property_value FROM product_property"
                + " WHERE property_key = 'gardenSource'");

        List<String> notices = run(cell("product_property", "lime/gardenSource", "property_key", "millSource", "gardenSource"));

        assertThat(only("SELECT count(*) FROM product_property WHERE property_key = 'millSource'")).isEqualTo("1");
        assertThat(notices).contains("left as edited: product_property lime/gardenSource, property_key");
    }

    @Test
    void changesNothingWhenRunTwice() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", OLD);
        String listed = cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW);
        run(listed);

        List<String> notices = run(listed);

        assertThat(held("insect_species", "sighting_notes", "battus-philenor")).isEqualTo(NEW);
        assertThat(notices).containsExactly("0 cells updated, 0 left as edited, 1 already right, 0 with no row");
    }

    @Test
    void refusesWithoutATableAndChangesNothing() throws Exception {
        hold("insect_species", "sighting_notes", "battus-philenor", OLD);

        assertThatThrownBy(() -> runInASavepoint(cell("insect_species", "battus-philenor", "sighting_notes", OLD, NEW)
                + ",\n" + cell("no_such_table", "battus-philenor", "sighting_notes", OLD, NEW)))
                .hasMessageContaining("no_such_table does not exist")
                .hasMessageContaining("Nothing was changed");

        assertThat(held("insect_species", "sighting_notes", "battus-philenor")).isEqualTo(OLD);
    }

    /** The standing database is seeded from the files, so it holds none of the old texts the real list looks for. */
    @Test
    void findsNothingToUpdateInADatabaseSeededFromTheFiles() throws Exception {
        List<String> notices = runScript(script());

        assertThat(notices).last().asString().startsWith("0 cells updated, ");
    }

    /** Every listed table and column is a real one, and no naturalist's own record is among them. */
    @Test
    void listsOnlyCatalogueTables() throws Exception {
        Matcher tables = Pattern.compile("(?m)^ *\\('([a-z_]+)', '").matcher(listed(script()));
        List<String> named = new ArrayList<>();
        while (tables.find()) {
            named.add(tables.group(1));
        }

        assertThat(named.stream().distinct()).containsExactlyInAnyOrder("insect_order", "insect_family", "insect_genus",
                "insect_species", "insect_life_stage", "plant_order", "plant_family", "plant_genus", "plant_species",
                "plant_program", "cultivar", "seed_lineage", "product_property", "compound_property", "clade",
                "arachnid_species");
    }

    private String cell(String table, String key, String column, String old, String replacement) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                     "SELECT format('(%L, %L, %L, %L, %L)', ?::text, ?::text, ?::text, md5(?), ?::text)")) {
            statement.setString(1, table);
            statement.setString(2, key);
            statement.setString(3, column);
            statement.setString(4, old);
            statement.setString(5, replacement);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getString(1);
            }
        }
    }

    private List<String> run(String cells) throws IOException, SQLException {
        String script = script();
        listed(script);
        return runScript(CELLS.matcher(script).replaceFirst(Matcher.quoteReplacement(cells)));
    }

    /** As {@link #run}, but a refusal leaves the test's transaction usable. */
    private void runInASavepoint(String cells) throws IOException, SQLException {
        execute("SAVEPOINT before_the_script");
        try {
            run(cells);
        } finally {
            execute("ROLLBACK TO SAVEPOINT before_the_script");
        }
    }

    private List<String> runScript(String script) throws SQLException {
        List<String> notices = new ArrayList<>();
        try (Statement statement = connection.createStatement()) {
            statement.execute(script);
            for (SQLWarning notice = statement.getWarnings(); notice != null; notice = notice.getNextWarning()) {
                notices.add(notice.getMessage());
            }
        }
        return notices;
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private static String listed(String script) {
        Matcher cells = CELLS.matcher(script);
        assertThat(cells.find()).as("the script marks its list of cells").isTrue();
        return cells.group();
    }

    private void hold(String table, String column, String name, String text) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                     "UPDATE " + table + " SET " + column + " = ? WHERE name = ?")) {
            statement.setString(1, text);
            statement.setString(2, name);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private String held(String table, String column, String name) throws SQLException {
        return only("SELECT " + column + " FROM " + table + " WHERE name = '" + name + "'");
    }

    private String only(String query) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(query)) {
            assertThat(row.next()).isTrue();
            return row.getString(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
