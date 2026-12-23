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
 * The one-off script that adds scientific names, formulas and products to the catalog search views
 * ({@code deploy/migrations/2026-12-23-catalog-search-names.sql}). It must leave each view as the domain's schema file
 * defines it, which is how the seeder built the standing database. Everything runs in the extension's rolled-back
 * transaction, so neither the old views nor the script's changes outlive the test.
 */
class CatalogSearchNamesMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-23-catalog-search-names.sql");

    private static final List<String> VIEWS = List.of("insect_catalog_token", "arachnid_catalog_token",
            "plant_catalog_token", "chemistry_catalog_token");

    private Connection connection;
    private List<String> declared;

    /** Each view holding no rows: another definition with the same four columns, which the script must replace. */
    @BeforeEach
    void viewsWithoutTheNames() throws SQLException {
        connection = rdbms.connection();
        declared = definitions();
        try (Statement statement = connection.createStatement()) {
            for (int i = 0; i < VIEWS.size(); i++) {
                String emptied = declared.get(i).replaceFirst(";\\s*$", "") + " LIMIT 0";
                statement.execute("CREATE OR REPLACE VIEW " + VIEWS.get(i) + " AS " + emptied);
            }
        }
    }

    @Test
    void leavesEachViewAsItsSchemaFileDefinesIt() throws Exception {
        assertThat(definitions()).isNotEqualTo(declared);

        runTheScript();

        assertThat(definitions()).isEqualTo(declared);
    }

    @Test
    void changesNothingWhenRunTwice() throws Exception {
        runTheScript();
        runTheScript();

        assertThat(definitions()).isEqualTo(declared);
    }

    @Test
    void refusesWithoutAView() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP VIEW chemistry_catalog_token CASCADE");
        }

        assertThatThrownBy(this::runTheScript).hasMessageContaining("one of them does not exist");
    }

    private void runTheScript() throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(SCRIPT, StandardCharsets.UTF_8));
        }
    }

    private List<String> definitions() throws SQLException {
        List<String> definitions = new ArrayList<>();
        try (Statement statement = connection.createStatement()) {
            for (String view : VIEWS) {
                try (ResultSet rows = statement.executeQuery("SELECT pg_get_viewdef('" + view + "'::regclass)")) {
                    rows.next();
                    definitions.add(rows.getString(1));
                }
            }
        }
        return definitions;
    }
}
