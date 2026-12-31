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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that adds the index on the page a trait names
 * ({@code deploy/migrations/2026-12-30-eol-trait-object-index.sql}), run on the standing database, whose
 * {@code eol_traits} the seeder built from the schema file. Everything runs in the extension's rolled-back transaction.
 */
class EolTraitObjectIndexMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-30-eol-trait-object-index.sql");

    private List<String> indexesOfTheSchemaFile;

    @BeforeEach
    void databaseWithoutTheIndex() throws SQLException {
        indexesOfTheSchemaFile = indexes();
        execute("DROP INDEX eol_traits.trait_object_page");
    }

    @Test
    void addsTheIndexOfTheSchemaFile() throws Exception {
        assertThat(indexes()).isNotEqualTo(indexesOfTheSchemaFile);

        execute(script());

        assertThat(indexes()).isEqualTo(indexesOfTheSchemaFile);
    }

    @Test
    void runTwice_isANoOp() throws Exception {
        execute(script());

        execute(script());

        assertThat(indexes()).isEqualTo(indexesOfTheSchemaFile);
    }

    @Test
    void withoutTheTraits_isRefused() throws SQLException {
        execute("ALTER SCHEMA eol_traits RENAME TO eol_traits_held_aside");

        assertThatThrownBy(() -> execute(script()))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("Refusing to add the trait object index");
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private static void execute(String sql) throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute(sql);
        }
    }

    private static List<String> indexes() throws SQLException {
        Connection connection = rdbms.connection();
        List<String> indexes = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT indexdef FROM pg_indexes WHERE schemaname = 'eol_traits'"
                     + " ORDER BY 1")) {
            while (rows.next()) {
                indexes.add(rows.getString(1));
            }
        }
        return indexes;
    }
}
