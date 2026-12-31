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
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that writes the swallowtail's armour text and corrects two sentences about its mimics
 * ({@code deploy/migrations/2026-12-30-armour-text-and-mimics.sql}). The standing database is seeded from the catalogue
 * files, so its texts are the ones the script must arrive at. Everything runs in the extension's rolled-back
 * transaction, so neither the older database it sets up nor the script's changes outlive the test.
 */
class ArmourTextAndMimicsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-30-armour-text-and-mimics.sql");

    private static final String INSECT_OLD = "Adults exhibit iridescent blue hindwing colouration that serves as a warning signal "
            + "reinforced by multiple unrelated species mimicking the pattern (Battus mimicry complex "
            + "including Papilio troilus and Limenitis arthemis).";
    private static final String INSECT_NEW = "Adults exhibit iridescent blue hindwing colouration that serves as a warning signal. "
            + "Elsewhere in its range unrelated species copy the pattern (the Battus mimicry complex, "
            + "including Papilio troilus and Limenitis arthemis); no mimics have evolved in California.";
    private static final String PLANT_OLD = "This chemical defence is mimicked by several co-occurring butterfly species (Spicebush "
            + "Swallowtail, Black Swallowtail).";
    private static final String PLANT_NEW = "Elsewhere in the butterfly's range, harmless species such as the Spicebush Swallowtail "
            + "and Black Swallowtail copy its warning colours. In California none is known to.";

    private Connection connection;
    private List<String> seeded;

    /** The three texts as a database initialized before the change holds them: no columns, and the old sentences. */
    @BeforeEach
    void anOlderDatabase() throws SQLException {
        connection = rdbms.connection();
        seeded = texts();
        assertThat(seeded).doesNotContainNull();
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    ALTER TABLE insect_life_stage
                        DROP COLUMN chemistry_description_preschool, DROP COLUMN chemistry_description_elementary,
                        DROP COLUMN chemistry_description_secondary, DROP COLUMN chemistry_description_university
                    """);
        }
        replaceIn("insect_species", INSECT_NEW, INSECT_OLD);
        replaceIn("plant_species", PLANT_NEW, PLANT_OLD);
    }

    @Test
    void anOlderDatabaseGetsTheTextsOfTheFiles() throws Exception {
        assertThat(runTheScript()).containsExactly("3 texts updated, 0 already right, 0 not found");

        assertThat(texts()).isEqualTo(seeded);
    }

    @Test
    void theColumnsAreWrittenWholeOrNotAtAll() throws Exception {
        runTheScript();

        assertThatThrownBy(() -> update("UPDATE insect_life_stage SET chemistry_description_secondary = NULL "
                + "WHERE name = 'battus-philenor-larva'"))
                .hasMessageContaining("insect_life_stage_chemistry_description_whole");
    }

    @Test
    void theWordsAroundACorrectedSentenceStay() throws Exception {
        update("UPDATE insect_species SET description_secondary = 'Before. " + INSECT_OLD + " After.' "
                + "WHERE name = 'battus-philenor'");

        runTheScript();

        assertThat(text("insect_species", "battus-philenor")).isEqualTo("Before. " + INSECT_NEW + " After.");
    }

    @Test
    void anEditedSentenceIsLeftAloneAndNamed() throws Exception {
        update("UPDATE plant_species SET description_secondary = 'Somebody wrote this.' "
                + "WHERE name = 'aristolochia-californica'");

        assertThat(runTheScript()).containsExactly(
                "left alone: plant_species aristolochia-californica, description_secondary",
                "2 texts updated, 0 already right, 1 not found");

        assertThat(text("plant_species", "aristolochia-californica")).isEqualTo("Somebody wrote this.");
    }

    @Test
    void aStageTheDatabaseDoesNotHoldIsNamed() throws Exception {
        update("UPDATE insect_life_stage SET name = 'elsewhere-larva' WHERE name = 'battus-philenor-larva'");

        assertThat(runTheScript()).containsExactly(
                "left alone: insect_life_stage battus-philenor-larva, chemistry_description",
                "2 texts updated, 0 already right, 1 not found");
    }

    @Test
    void anArmourTextSomebodyWroteIsLeftAlone() throws Exception {
        runTheScript();
        update("UPDATE insect_life_stage SET chemistry_description_preschool = 'Somebody wrote this.' "
                + "WHERE name = 'battus-philenor-larva'");

        assertThat(runTheScript()).containsExactly(
                "left alone: insect_life_stage battus-philenor-larva, chemistry_description",
                "0 texts updated, 2 already right, 1 not found");
    }

    @Test
    void aSecondRunChangesNothing() throws Exception {
        runTheScript();

        assertThat(runTheScript()).containsExactly("0 texts updated, 3 already right, 0 not found");
        assertThat(texts()).isEqualTo(seeded);
    }

    @Test
    void refusesWithoutATable() throws Exception {
        update("ALTER TABLE plant_species RENAME TO plant_species_elsewhere");

        Savepoint before = connection.setSavepoint();
        assertThatThrownBy(this::runTheScript).hasMessageContaining("Nothing was changed");
        connection.rollback(before);

        assertThat(text("insect_species", "battus-philenor")).contains(INSECT_OLD);
        assertThatThrownBy(this::texts).hasMessageContaining("chemistry_description_preschool");
    }

    /** Runs the script and answers what it said, one entry for each notice of its own. */
    private List<String> runTheScript() throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(SCRIPT, StandardCharsets.UTF_8));
            List<String> said = new ArrayList<>();
            for (SQLWarning notice = statement.getWarnings(); notice != null; notice = notice.getNextWarning()) {
                // "column already exists, skipping" is Postgres speaking
                if (!notice.getMessage().contains("already exists")) said.add(notice.getMessage());
            }
            return said;
        }
    }

    private void replaceIn(String table, String from, String to) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE " + table
                     + " SET description_secondary = replace(description_secondary, ?, ?)")) {
            statement.setString(1, from);
            statement.setString(2, to);
            statement.executeUpdate();
        }
    }

    private void update(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private List<String> texts() throws SQLException {
        List<String> texts = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("""
                     SELECT chemistry_description_preschool, chemistry_description_elementary,
                            chemistry_description_secondary, chemistry_description_university
                     FROM insect_life_stage WHERE name = 'battus-philenor-larva'
                     """)) {
            row.next();
            for (int column = 1; column <= 4; column++) texts.add(row.getString(column));
        }
        texts.add(text("insect_species", "battus-philenor"));
        texts.add(text("plant_species", "aristolochia-californica"));
        return texts;
    }

    private String text(String table, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                     "SELECT description_secondary FROM " + table + " WHERE name = ?")) {
            statement.setString(1, name);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getString(1);
            }
        }
    }
}
