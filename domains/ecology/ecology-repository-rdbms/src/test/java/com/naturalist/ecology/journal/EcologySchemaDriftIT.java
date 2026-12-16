package com.naturalist.ecology.journal;

import com.naturalist.persistence.test.DboSchemaValidator;
import com.naturalist.persistence.test.RdbmsDataSource;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Anti-drift guard for the ecology ACL. Builds the schema from {@code schema/ecology.sql} in a throwaway
 * Postgres schema and asserts it matches every {@link com.naturalist.persistence.DboSchema} in the module.
 */
class EcologySchemaDriftIT {

    private static final String SCRATCH = "ecology_drift_check";

    @Test
    void ddlMatchesEveryDboSchema() throws Exception {
        try (Connection c = RdbmsDataSource.shared().getConnection()) {
            c.setAutoCommit(true);
            exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
            exec(c, "CREATE SCHEMA " + SCRATCH);
            try {
                exec(c, "SET search_path TO " + SCRATCH);
                applyDdl(c, "schema/ecology.sql");
                List<String> problems =
                        DboSchemaValidator.validate(c, SCRATCH, DboSchemaValidator.discover("com.naturalist.ecology"));
                assertThat(problems).as("schema drift").isEmpty();
            } finally {
                exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
                exec(c, "SET search_path TO public");
            }
        }
    }

    /**
     * The share is stored flat on {@code sighting_photo}, in columns the key-only {@link DboSchemaValidator} does not
     * see: each one the DBO maps is there, and nullable, since a private photo has none.
     */
    @Test
    void sightingPhotoHasTheNullableShareColumns() throws Exception {
        try (Connection c = RdbmsDataSource.shared().getConnection()) {
            c.setAutoCommit(true);
            exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
            exec(c, "CREATE SCHEMA " + SCRATCH);
            try {
                exec(c, "SET search_path TO " + SCRATCH);
                applyDdl(c, "schema/ecology.sql");
                List<String> columns = new ArrayList<>();
                try (Statement s = c.createStatement(); ResultSet rows = s.executeQuery(
                             "SELECT column_name || ' ' || is_nullable FROM information_schema.columns"
                                     + " WHERE table_schema = '" + SCRATCH + "' AND table_name = 'sighting_photo'"
                                     + " AND column_name LIKE 'share%' ORDER BY 1")) {
                    while (rows.next()) {
                        columns.add(rows.getString(1));
                    }
                }
                assertThat(columns).containsExactly(
                        "share_note YES",
                        "share_reviewed_on YES",
                        "share_status YES",
                        "share_subject_domain YES",
                        "share_subject_name YES",
                        "share_subject_rank YES",
                        "share_submitted_on YES");
            } finally {
                exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
                exec(c, "SET search_path TO public");
            }
        }
    }

    private static void applyDdl(Connection c, String resource) throws Exception {
        String sql;
        try (InputStream in = EcologySchemaDriftIT.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("missing resource " + resource);
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String stmt : sql.split(";")) {
            if (!stmt.isBlank()) exec(c, stmt);
        }
    }

    private static void exec(Connection c, String sql) throws Exception {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }
}
