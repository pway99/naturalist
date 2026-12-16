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
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off script that gives a sighting photo its share columns
 * ({@code deploy/migrations/2026-12-17-sighting-photo-share.sql}), run in a scratch schema holding {@code sighting} and
 * {@code sighting_photo} as they stood after the 2026-12-16 photo store (pinned here, not today's {@code ecology.sql}),
 * with one photo. The columns it must leave are pinned here too, so a later column is checked by its own migration's
 * test. Everything runs in the extension's rolled-back transaction, so the schema, the rows and the script's changes
 * never outlive the test.
 */
class SightingPhotoShareMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BEFORE = "sighting_photo_share_before";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-17-sighting-photo-share.sql");

    /** {@code sighting} (only the key the photo refers to) and {@code sighting_photo} as of 2026-12-16. */
    private static final String SCHEMA_BEFORE = """
            CREATE TABLE sighting (
                id UUID PRIMARY KEY
            );
            CREATE TABLE sighting_photo (
                id            UUID PRIMARY KEY,
                sighting_id   UUID         NOT NULL REFERENCES sighting (id),
                date_added    TIMESTAMPTZ  NOT NULL,
                photo_id      UUID         NOT NULL
            );
            """;

    private Connection connection;

    @BeforeEach
    void databaseBeforeShares() throws Exception {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + BEFORE);
            statement.execute("SET LOCAL search_path TO " + BEFORE);
            for (String ddl : SCHEMA_BEFORE.split(";")) {
                if (!ddl.isBlank()) {
                    statement.execute(ddl);
                }
            }
            statement.execute("INSERT INTO sighting (id) VALUES ('026ec000-0001-7000-8000-ec0100000001')");
            statement.execute("INSERT INTO sighting_photo (id, sighting_id, date_added, photo_id) VALUES"
                    + " ('026ec000-0001-7000-8000-ec0400000001', '026ec000-0001-7000-8000-ec0100000001',"
                    + " '2026-04-04T18:20:00Z', '019b2a00-0011-7000-8000-000000000011')");
        }
    }

    @Test
    void addsTheSevenShareColumns_nullable_asEcologySqlDefinesThem() throws Exception {
        runTheScript();

        assertThat(columns()).containsExactly(
                "sighting_photo.date_added timestamp with time zone - NO",
                "sighting_photo.id uuid - NO",
                "sighting_photo.photo_id uuid - NO",
                "sighting_photo.share_note text - YES",
                "sighting_photo.share_reviewed_on timestamp with time zone - YES",
                "sighting_photo.share_status character varying 16 YES",
                "sighting_photo.share_subject_domain character varying 64 YES",
                "sighting_photo.share_subject_name character varying 128 YES",
                "sighting_photo.share_subject_rank character varying 32 YES",
                "sighting_photo.share_submitted_on timestamp with time zone - YES",
                "sighting_photo.sighting_id uuid - NO");
    }

    @Test
    void addsTheShareStatusIndex_asEcologySqlDefinesIt() throws Exception {
        runTheScript();

        assertThat(strings("SELECT indexdef FROM pg_indexes WHERE schemaname = '" + BEFORE + "'"
                + " AND indexname = 'sighting_photo_share_status_idx'"))
                .singleElement().asString()
                .endsWith("USING btree (share_status, share_submitted_on)");
    }

    @Test
    void leavesEveryPhotoPrivate() throws Exception {
        runTheScript();

        assertThat(strings("SELECT id || ' ' || coalesce(share_status, 'private') FROM sighting_photo"))
                .containsExactly("026ec000-0001-7000-8000-ec0400000001 private");
    }

    @Test
    void refusesWhenRunTwice() throws Exception {
        runTheScript();
        List<String> snapshot = snapshot();

        assertThatThrownBy(this::runTheScriptRecoveringFromRefusal).hasMessageContaining("already has a share column");
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    @Test
    void refusesWithoutTheTable() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE sighting_photo");
        }

        assertThatThrownBy(this::runTheScriptRecoveringFromRefusal).hasMessageContaining("the table does not exist");
    }

    @Test
    void isOneDoBlock_andDropsNothing() throws IOException {
        List<String> parts = Arrays.stream(script().split("\\$share\\$")).map(String::strip).toList();

        assertThat(parts).hasSize(3);
        assertThat(script().toUpperCase(Locale.ROOT)).doesNotContain("DROP ");
    }

    private void runTheScript() throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(script());
        }
    }

    /** A refused run aborts the test's transaction, so it runs under a savepoint that is rolled back before the failure is rethrown. */
    private void runTheScriptRecoveringFromRefusal() throws IOException, SQLException {
        Savepoint savepoint = connection.setSavepoint();
        try {
            runTheScript();
        } catch (SQLException refused) {
            connection.rollback(savepoint);
            throw refused;
        }
    }

    private List<String> snapshot() throws SQLException {
        List<String> snapshot = new ArrayList<>(columns());
        snapshot.addAll(strings("SELECT 'sighting_photo ' || p::text FROM sighting_photo p ORDER BY 1"));
        return snapshot;
    }

    private static String script() throws IOException {
        return Files.readString(SCRIPT, StandardCharsets.UTF_8);
    }

    private List<String> columns() throws SQLException {
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' '"
                + " || coalesce(character_maximum_length::text, '-') || ' ' || is_nullable"
                + " FROM information_schema.columns WHERE table_schema = '" + BEFORE + "'"
                + " AND table_name = 'sighting_photo' ORDER BY 1");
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
