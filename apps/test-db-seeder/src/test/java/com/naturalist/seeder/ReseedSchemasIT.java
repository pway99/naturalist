package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Every schema file applies to a database that already holds all of them, the state a reseed starts from: the catalog
 * views read the domains' tables, so a table a view reads must be dropped with {@code CASCADE}. A new database never
 * shows this. The search path is a scratch schema alone, so no drop can reach the standing database's {@code public}
 * tables, and the extension rolls the scratch schema back.
 */
class ReseedSchemasIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "reseed_scratch";

    @Test
    void everySchema_appliesOverAnAlreadySeededDatabase() throws Exception {
        Connection connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCRATCH);
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
            applyEverySchema(statement);

            assertThatCode(() -> applyEverySchema(statement)).doesNotThrowAnyException();
        }
    }

    private static void applyEverySchema(Statement statement) throws IOException, SQLException {
        for (String schema : DeploymentDbInitializer.SCHEMAS) {
            statement.execute(resource("schema/" + schema + ".sql"));
        }
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = ReseedSchemasIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Schema resource not found: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
