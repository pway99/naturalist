package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The deployment schema check against the standing database, which the seeder builds from the same schema files.
 * Each test runs in its own rolled-back transaction, so the column it drops never leaves it.
 */
class DeploymentSchemaDriftIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Test
    void currentSchema_hasNoDrift() throws SQLException {
        assertThat(DeploymentDbInitializer.drift(rdbms.connection())).isEmpty();
    }

    /** The shape of the 2026-11 deployment database: initialized before the observation area columns arrived. */
    @Test
    void missingColumns_areNamed() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE insect_observation DROP CONSTRAINT insect_observation_area_pair,"
                    + " DROP COLUMN area_lat, DROP COLUMN area_lon");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactlyInAnyOrder("missing insect_observation.area_lat integer NULL",
                        "missing insect_observation.area_lon integer NULL");
    }

    @Test
    void unexpectedColumn_isNamed() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE insect_observation ADD COLUMN retired TEXT NOT NULL DEFAULT ''");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactly("unexpected insect_observation.retired text NOT NULL");
    }

    /** The EOL hierarchy's tables are in schema {@code eol_hierarchy}, and the check reads them there. */
    @Test
    void missingEolColumn_isNamedWithItsSchema() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE eol_hierarchy.taxon DROP COLUMN landmark");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactly("missing eol_hierarchy.taxon.landmark smallint NULL");
    }

    @Test
    void unexpectedEolColumn_isNamedWithItsSchema() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE eol_hierarchy.release ADD COLUMN retired TEXT NOT NULL DEFAULT ''");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactly("unexpected eol_hierarchy.release.retired text NOT NULL");
    }

    /** The EOL traits' tables are in schema {@code eol_traits}, and the check reads them there. */
    @Test
    void missingEolTraitsColumn_isNamedWithItsSchema() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE eol_traits.trait DROP COLUMN sample_size");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactly("missing eol_traits.trait.sample_size text NULL");
    }

    @Test
    void unexpectedEolTraitsColumn_isNamedWithItsSchema() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("ALTER TABLE eol_traits.citation ADD COLUMN retired TEXT NOT NULL DEFAULT ''");
        }
        assertThat(DeploymentDbInitializer.drift(rdbms.connection()))
                .containsExactly("unexpected eol_traits.citation.retired text NOT NULL");
    }

    @Test
    void drift_leavesNoExpectedSchemaBehind() throws SQLException {
        DeploymentDbInitializer.drift(rdbms.connection());
        try (Statement statement = rdbms.connection().createStatement();
             ResultSet rows = statement.executeQuery("SELECT count(*) FROM information_schema.schemata"
                     + " WHERE schema_name IN ('naturalist_expected', 'naturalist_expected_eol',"
                     + " 'naturalist_expected_eol_traits')")) {
            rows.next();
            assertThat(rows.getLong(1)).isZero();
        }
    }
}
