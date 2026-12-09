package com.naturalist.authority.eol.hierarchy;

import com.naturalist.persistence.test.DboSchemaValidator;
import com.naturalist.persistence.test.RdbmsDataSource;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Anti-drift guard for the EOL hierarchy ACL. Builds the schema from {@code schema/eol.sql} in a throwaway
 * Postgres schema and asserts it matches every {@link com.naturalist.persistence.DboSchema} declared in the
 * module. Runs on its own connection (no seed data required) and drops its scratch schema again.
 */
class EolSchemaDriftIT {

    private static final String SCRATCH = "eol_drift_check";

    @Test
    void ddlMatchesEveryDboSchema() throws Exception {
        try (Connection c = RdbmsDataSource.shared().getConnection()) {
            c.setAutoCommit(true);
            exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
            exec(c, "CREATE SCHEMA " + SCRATCH);
            try {
                exec(c, "SET search_path TO " + SCRATCH);
                applyDdl(c, "schema/eol.sql");
                List<String> problems = DboSchemaValidator.validate(c, SCRATCH,
                        DboSchemaValidator.discover("com.naturalist.authority.eol.hierarchy"));
                assertThat(problems).as("schema drift").isEmpty();
            } finally {
                exec(c, "DROP SCHEMA IF EXISTS " + SCRATCH + " CASCADE");
                exec(c, "SET search_path TO public");
            }
        }
    }

    private static void applyDdl(Connection c, String resource) throws Exception {
        String sql;
        try (InputStream in = EolSchemaDriftIT.class.getClassLoader().getResourceAsStream(resource)) {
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
