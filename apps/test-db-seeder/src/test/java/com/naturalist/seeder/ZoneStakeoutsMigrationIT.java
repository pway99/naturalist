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
 * The one-off script that lets a stakeout watch a zone ({@code deploy/migrations/2026-12-29-zone-stakeouts.sql}), run
 * in a scratch schema holding {@code stakeout} and {@code stakeout_find} as they stood before it (pinned here, not
 * today's {@code ecology.sql}), with one organism's stakeout and its one find. The columns and checks it must leave are
 * pinned here too, with the two new checks' definitions, so a later column or check is checked by its own migration's
 * test. Everything runs in the extension's rolled-back transaction, so the schema, the rows and the script's changes
 * never outlive the test.
 */
class ZoneStakeoutsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "zone_stakeouts_before";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-29-zone-stakeouts.sql");

    private static final String STAKEOUT = "026ec000-0001-7000-8000-ec0200000001";

    private static final String ZONE = "026ec000-0001-7000-8000-ec0900000001";

    /** {@code stakeout} and {@code stakeout_find} as of 2026-12-28. */
    private static final String SCHEMA_BEFORE = """
            CREATE TABLE stakeout (
                id               UUID PRIMARY KEY,
                observed_by      VARCHAR(128) NOT NULL,
                target_domain    VARCHAR(64)  NOT NULL,
                target_rank      VARCHAR(32)  NOT NULL,
                target_name      VARCHAR(128) NOT NULL,
                target_count     INTEGER,
                target_stage     VARCHAR(40),
                started_on       TIMESTAMPTZ  NOT NULL,
                duration_seconds BIGINT       NOT NULL,
                zone_id          UUID,
                sub_zone_name    VARCHAR(64),
                area_lat         INTEGER,
                area_lon         INTEGER,
                notes            TEXT,
                CONSTRAINT stakeout_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL)),
                CONSTRAINT stakeout_sub_zone_has_zone CHECK (sub_zone_name IS NULL OR zone_id IS NOT NULL)
            );
            CREATE TABLE stakeout_find (
                id             UUID PRIMARY KEY,
                stakeout_id    UUID         NOT NULL REFERENCES stakeout (id),
                subject_domain VARCHAR(64)  NOT NULL,
                subject_rank   VARCHAR(32)  NOT NULL,
                subject_name   VARCHAR(128) NOT NULL,
                kind           VARCHAR(32)  NOT NULL,
                count          INTEGER      NOT NULL
            );
            """;

    /** The two checks the script adds, as {@code pg_get_constraintdef} prints them. */
    private static final String FIND_CHECK = "stakeout_find_visitor_or_spotted CHECK ((((kind IS NOT NULL)"
            + " AND (count IS NOT NULL) AND (words IS NULL) AND (looked_where IS NULL) AND (subject_domain IS NOT NULL)"
            + " AND (subject_rank IS NOT NULL) AND (subject_name IS NOT NULL)) OR ((kind IS NULL)"
            + " AND (((subject_domain IS NOT NULL) AND (subject_rank IS NOT NULL) AND (subject_name IS NOT NULL))"
            + " OR ((subject_domain IS NULL) AND (subject_rank IS NULL) AND (subject_name IS NULL)"
            + " AND (words IS NOT NULL))))))";

    private static final String STAKEOUT_CHECK = "stakeout_target_or_zone CHECK ((((target_domain IS NOT NULL)"
            + " AND (target_rank IS NOT NULL) AND (target_name IS NOT NULL)) OR ((target_domain IS NULL)"
            + " AND (target_rank IS NULL) AND (target_name IS NULL) AND (target_count IS NULL)"
            + " AND (target_stage IS NULL) AND (zone_id IS NOT NULL))))";

    private Connection connection;

    @BeforeEach
    void databaseBeforeZoneStakeouts() throws Exception {
        connection = rdbms.connection();
        execute("CREATE SCHEMA " + BEFORE);
        execute("SET LOCAL search_path TO " + BEFORE);
        for (String ddl : SCHEMA_BEFORE.split(";")) {
            if (!ddl.isBlank()) {
                execute(ddl);
            }
        }
        execute("INSERT INTO stakeout (id, observed_by, target_domain, target_rank, target_name, target_count,"
                + " started_on, duration_seconds) VALUES ('" + STAKEOUT + "', 'patrick', 'plants', 'SPECIES',"
                + " 'borago-officinalis', 1, '2026-04-04T18:20:00Z', 600)");
        execute("INSERT INTO stakeout_find (id, stakeout_id, subject_domain, subject_rank, subject_name, kind, count)"
                + " VALUES ('026ec000-0001-7000-8000-ec0300000001', '" + STAKEOUT + "', 'insects', 'SPECIES',"
                + " 'apis-mellifera', 'NECTAR_FROM', 4)");
    }

    @Test
    void leavesColumnsAsEcologySqlDefinesThem() throws Exception {
        runTheScript();

        assertThat(columns()).containsExactly(
                "stakeout.area_lat integer - YES",
                "stakeout.area_lon integer - YES",
                "stakeout.duration_seconds bigint - NO",
                "stakeout.id uuid - NO",
                "stakeout.notes text - YES",
                "stakeout.observed_by character varying 128 NO",
                "stakeout.started_on timestamp with time zone - NO",
                "stakeout.sub_zone_name character varying 64 YES",
                "stakeout.target_count integer - YES",
                "stakeout.target_domain character varying 64 YES",
                "stakeout.target_name character varying 128 YES",
                "stakeout.target_rank character varying 32 YES",
                "stakeout.target_stage character varying 40 YES",
                "stakeout.zone_id uuid - YES",
                "stakeout_find.count integer - YES",
                "stakeout_find.id uuid - NO",
                "stakeout_find.kind character varying 32 YES",
                "stakeout_find.looked_where character varying 16 YES",
                "stakeout_find.stakeout_id uuid - NO",
                "stakeout_find.subject_domain character varying 64 YES",
                "stakeout_find.subject_name character varying 128 YES",
                "stakeout_find.subject_rank character varying 32 YES",
                "stakeout_find.words character varying 200 YES");
        assertThat(strings("SELECT c.conname FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace"
                + " WHERE n.nspname = '" + BEFORE + "' AND c.contype = 'c' ORDER BY 1"))
                .containsExactly("stakeout_area_pair", "stakeout_find_visitor_or_spotted", "stakeout_sub_zone_has_zone",
                        "stakeout_target_or_zone");
    }

    @Test
    void leavesTheNewChecksAsPinnedHere() throws Exception {
        runTheScript();

        assertThat(newChecks()).containsExactly(FIND_CHECK, STAKEOUT_CHECK);
    }

    @Test
    void leavesTheStoredStakeoutUnchanged() throws Exception {
        List<String> stored = rows();

        runTheScript();

        // the two new columns are null on the stored find, at the end of its row
        assertThat(rows()).containsExactly(stored.get(0).replaceFirst("\\)$", ",,)"), stored.get(1));
    }

    @Test
    void runAgain_changesNothing() throws Exception {
        runTheScript();
        List<String> snapshot = snapshot();

        runTheScript();

        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void acceptsAZoneStakeoutAndAFindInWords() throws Exception {
        runTheScript();

        execute(zoneStakeout("'" + ZONE + "'"));
        execute("INSERT INTO stakeout_find (id, stakeout_id, words, looked_where) VALUES"
                + " ('026ec000-0001-7000-8000-ec0300000002', '026ec000-0001-7000-8000-ec0200000002',"
                + " 'tiny green beetle', 'UNDER_A_LEAF')");

        assertThat(strings("SELECT words FROM stakeout_find WHERE words IS NOT NULL"))
                .containsExactly("tiny green beetle");
    }

    @Test
    void refusesAStakeoutWithNeitherTargetNorZone() throws Exception {
        runTheScript();

        assertThatThrownBy(() -> execute(zoneStakeout("NULL"))).hasMessageContaining("stakeout_target_or_zone");
    }

    @Test
    void refusesAFindWithNeitherNameNorWords() throws Exception {
        runTheScript();

        assertThatThrownBy(() -> execute("INSERT INTO stakeout_find (id, stakeout_id, looked_where) VALUES"
                + " ('026ec000-0001-7000-8000-ec0300000002', '" + STAKEOUT + "', 'IN_THE_AIR')"))
                .hasMessageContaining("stakeout_find_visitor_or_spotted");
    }

    @Test
    void refusesAVisitorWithWords() throws Exception {
        runTheScript();

        assertThatThrownBy(() -> execute("UPDATE stakeout_find SET words = 'buzzing'"))
                .hasMessageContaining("stakeout_find_visitor_or_spotted");
    }

    private static String zoneStakeout(String zoneId) {
        return "INSERT INTO stakeout (id, observed_by, started_on, duration_seconds, zone_id) VALUES"
                + " ('026ec000-0001-7000-8000-ec0200000002', 'patrick', '2026-04-05T18:20:00Z', 600, " + zoneId + ")";
    }

    private List<String> newChecks() throws SQLException {
        return strings("SELECT c.conname || ' ' || pg_get_constraintdef(c.oid) FROM pg_constraint c"
                + " JOIN pg_namespace n ON n.oid = c.connamespace WHERE n.nspname = '" + BEFORE + "'"
                + " AND c.conname IN ('stakeout_find_visitor_or_spotted', 'stakeout_target_or_zone') ORDER BY 1");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void runTheScript() throws IOException, SQLException {
        execute(Files.readString(SCRIPT, StandardCharsets.UTF_8));
    }

    private List<String> snapshot() throws SQLException {
        List<String> snapshot = new ArrayList<>(columns());
        snapshot.addAll(rows());
        snapshot.addAll(strings("SELECT c.conname || ' ' || pg_get_constraintdef(c.oid) FROM pg_constraint c"
                + " JOIN pg_namespace n ON n.oid = c.connamespace WHERE n.nspname = '" + BEFORE + "' ORDER BY 1"));
        return snapshot;
    }

    /** The stored find, then the stored stakeout. */
    private List<String> rows() throws SQLException {
        List<String> rows = new ArrayList<>(strings("SELECT f::text FROM stakeout_find f ORDER BY 1"));
        rows.addAll(strings("SELECT s::text FROM stakeout s ORDER BY 1"));
        return rows;
    }

    private List<String> columns() throws SQLException {
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + BEFORE + "'"
                + " AND table_name IN ('stakeout', 'stakeout_find') ORDER BY table_name, column_name");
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
