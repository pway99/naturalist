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
 * The one-off script that adds the rank to the citation association's unique constraint
 * ({@code deploy/migrations/2026-12-24-citation-association-unique-by-rank.sql}), run in a scratch schema that is the
 * whole search path, so nothing it names can reach the standing database's {@code public} schema. Each test runs in the
 * extension's rolled-back transaction, so the scratch schema never outlives it.
 */
class CitationUniqueByRankMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "citation_unique_by_rank_scratch";

    private static final Path SCRIPT =
            Path.of("../../deploy/migrations/2026-12-24-citation-association-unique-by-rank.sql");

    private static final String GENUS_CITRUS = "('019b1beb-d900-7886-8348-4914a9e51501', 1, 'plants', 'GENUS', 'citrus')";

    private static final String SPECIES_CITRUS =
            "('019b1beb-d901-7ad3-b8dc-75b4353ceaf1', 1, 'plants', 'SPECIES', 'citrus')";

    private static final String GENUS_CITRUS_AGAIN =
            "('019b1beb-d902-7000-8000-000000000001', 1, 'plants', 'GENUS', 'citrus')";

    private Connection connection;

    /** The table as the schema file created it before the rank joined the constraint, holding one association. */
    @BeforeEach
    void tableBeforeTheRank() throws SQLException {
        connection = rdbms.connection();
        execute("CREATE SCHEMA " + SCRATCH);
        execute("SET LOCAL search_path TO " + SCRATCH);
        execute("""
                CREATE TABLE citation_association (
                    id             UUID PRIMARY KEY,
                    citation_id    BIGINT       NOT NULL,
                    subject_domain VARCHAR(64)  NOT NULL,
                    subject_rank   VARCHAR(32)  NOT NULL,
                    subject_name   VARCHAR(128) NOT NULL,
                    note           TEXT,
                    CONSTRAINT citation_association_citation_subject UNIQUE (citation_id, subject_domain, subject_name)
                )""");
        associate(GENUS_CITRUS);
    }

    @Test
    void acceptsOneCitationOnTwoRanksOfOneName() throws Exception {
        runTheScript();

        associate(SPECIES_CITRUS);

        assertThat(strings("SELECT subject_rank FROM citation_association ORDER BY 1"))
                .containsExactly("GENUS", "SPECIES");
    }

    @Test
    void stillRefusesTheSameCitationTwiceOnOneSubject() throws Exception {
        runTheScript();

        assertThatThrownBy(() -> associate(GENUS_CITRUS_AGAIN))
                .hasMessageContaining("citation_association_citation_subject");
    }

    @Test
    void runTwice_isANoOp() throws Exception {
        runTheScript();
        associate(SPECIES_CITRUS);
        List<String> before = snapshot();

        runTheScript();

        assertThat(snapshot()).isEqualTo(before);
    }

    private void runTheScript() throws IOException, SQLException {
        execute(Files.readString(SCRIPT, StandardCharsets.UTF_8));
    }

    private void associate(String row) throws SQLException {
        execute("INSERT INTO citation_association (id, citation_id, subject_domain, subject_rank, subject_name) VALUES "
                + row);
    }

    /** The table's constraints, each with the oid that changes when it is recreated, and its rows. */
    private List<String> snapshot() throws SQLException {
        List<String> snapshot = strings("SELECT oid || ' ' || pg_get_constraintdef(oid) FROM pg_constraint"
                + " WHERE conrelid = 'citation_association'::regclass ORDER BY 1");
        snapshot.addAll(strings("SELECT a::text FROM citation_association a ORDER BY 1"));
        return snapshot;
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
}
