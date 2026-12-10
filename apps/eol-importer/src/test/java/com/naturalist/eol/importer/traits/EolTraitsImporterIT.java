package com.naturalist.eol.importer.traits;

import com.naturalist.authority.eol.traits.EolTermName;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.ddd.NamedValues;
import com.naturalist.eol.importer.EolImporter;
import com.naturalist.eol.importer.ImportSchemas;
import com.naturalist.persistence.test.RdbmsDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The traits importer against the standing test database, in scratch schemas {@code eol_traits_it_<8 letters>} and
 * its {@code _next} / {@code _previous}, which every test drops in a {@code finally}. It reads {@code eol_traits},
 * which the seeder wrote from the same sample through the rdbms repositories, and never writes it.
 *
 * <p>The fixture ({@code traits-fixture/}, built by {@code build_trait_fixture.py}) is the sample as the export writes
 * it, columns shuffled, plus one row per rejection reason, record R9-PK7, whose texts carry quotes, commas,
 * newlines, tabs and markup, and record R9-PK9, whose normalised measurement is written as a fraction.
 */
class EolTraitsImporterIT {

    private static final List<String> FIXTURE_FILES = List.of("traits.csv", "trait_people.csv", "metadata.csv",
            "trait_metadata.csv", "inferred.csv", "terms.csv", "term_parents.csv", "resources.csv", "unreadable.csv",
            "source.txt", "resources.json", "licences.tsv");
    private static final String SEEDED = "eol_traits";
    private static final String TRICKY_PK = "r9-pk7";
    private static final String FRACTION_PK = "r9-pk9";
    private static final String TRICKY = "He wrote \"never\", then, on a new line:\nsee <b>Table 2</b>,\tcolumn 3;"
            + " \"\"quoted\"\" twice";
    private static final String PALEOBIOLOGY = "The Paleobiology Database, https://paleobiodb.org";
    private static final String UNKNOWN_TERM = "http://example.org/terms/unknown-value";
    private static final String FOSSIL_FIRST = "http://eol.org/schema/terms/FossilFirst";
    private static final int SEEDED_TRAITS = 37;
    /** The sample's records, R9-PK7 and R9-PK9. */
    private static final int LOADED_TRAITS = SEEDED_TRAITS + 2;

    private final DataSource dataSource = RdbmsDataSource.shared();

    @TempDir
    Path temp;

    @FunctionalInterface
    private interface ScratchTest {
        void run(ImportSchemas schemas) throws Exception;
    }

    /** Runs {@code test} on a fresh scratch base schema and drops all three schemas afterwards, failed or not. */
    private void inScratchSchemas(ScratchTest test) throws Exception {
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            letters.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        ImportSchemas schemas = new ImportSchemas("eol_traits_it_" + letters);
        try {
            test.run(schemas);
        } finally {
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                for (String schema : List.of(schemas.live(), schemas.next(), schemas.previous())) {
                    statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // fixture
    // ---------------------------------------------------------------------------------------------------------------

    /** A fresh copy of the fixture under {@code temp/name}. */
    private Path fixture(String name) throws IOException {
        Path directory = Files.createDirectories(temp.resolve(name));
        for (String file : FIXTURE_FILES) {
            try (InputStream in = EolTraitsImporterIT.class.getResourceAsStream("/traits-fixture/" + file)) {
                Files.write(directory.resolve(file), in.readAllBytes());
            }
        }
        return directory;
    }

    private Path archive() throws IOException {
        Path archive = temp.resolve("traits-fixture-archive.txt");
        if (!Files.exists(archive)) {
            try (InputStream in = EolTraitsImporterIT.class.getResourceAsStream("/traits-fixture-archive.txt")) {
                Files.write(archive, in.readAllBytes());
            }
        }
        return archive;
    }

    private static String md5(Path file) throws IOException, NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(Files.readAllBytes(file)));
    }

    /** Appends a row to {@code file} under its (shuffled) header, every field quoted, blank where not named. */
    private static void appendRow(Path directory, String file, Map<String, String> values) throws IOException {
        Path path = directory.resolve(file);
        String header = Files.readAllLines(path, StandardCharsets.UTF_8).get(0);
        List<String> cells = new ArrayList<>();
        for (String column : header.split(",", -1)) {
            String value = values.getOrDefault(column, "");
            cells.add("\"" + value.replace("\"", "\"\"") + "\"");
        }
        Files.writeString(path, String.join(",", cells) + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    /** Replaces the {@code key=} line of the fixture's source.txt. */
    private static void sourceLine(Path directory, String key, String value) throws IOException {
        Path path = directory.resolve("source.txt");
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lines.add(line.startsWith(key + "=") ? key + "=" + value : line);
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // running the importer
    // ---------------------------------------------------------------------------------------------------------------

    private int load(ImportSchemas schemas, Path directory, String md5) throws IOException {
        return EolImporter.run(new String[]{"traits", "load", "--archive", archive().toString(), "--md5", md5,
                "--dir", directory.toString(), "--snapshot", "2026-06-26", "--zenodo-record", "22927080",
                "--resources", directory.resolve("resources.json").toString(),
                "--licences", directory.resolve("licences.tsv").toString(), "--release-licence", "cc-by-4.0",
                "--schema", schemas.live(), "--report-dir", temp.resolve("reports").toString()}, dataSource);
    }

    private int load(ImportSchemas schemas, Path directory) throws Exception {
        return load(schemas, directory, md5(archive()));
    }

    private int command(String command, ImportSchemas schemas) {
        return EolImporter.run(new String[]{"traits", command, "--schema", schemas.live()}, dataSource);
    }

    private String report() throws IOException {
        return Files.readString(temp.resolve("reports").resolve("traits-2026-06-26-report.md"), StandardCharsets.UTF_8);
    }

    private static long reportCount(String report, String row) {
        Matcher matcher = Pattern.compile("^\\| " + Pattern.quote(row) + " \\| (\\d+) \\|",
                Pattern.MULTILINE).matcher(report);
        assertThat(matcher.find()).as(row).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // reading the database
    // ---------------------------------------------------------------------------------------------------------------

    private long count(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private String single(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).as(sql).isTrue();
            return rows.getString(1);
        }
    }

    private boolean schemaExists(String schema) throws SQLException {
        return count("SELECT count(*) FROM pg_namespace WHERE nspname = '" + schema + "'") > 0;
    }

    private long difference(String left, String right) throws SQLException {
        return count("SELECT count(*) FROM (" + left + " EXCEPT " + right + ") d");
    }

    /** Every table of the schema as natural values: URIs, texts and slugs in place of the numeric ids. */
    private static Map<String, String> tables(String s) {
        return Map.of(
                "resource", "SELECT id, slug, title, partner, partner_home, description, repository_id, zenodo_record,"
                + " licence, licence_origin FROM " + s + ".resource",
                "term", "SELECT slug, uri, label, kind FROM " + s + ".term",
                "term_parent", "SELECT t.uri, p.uri FROM " + s + ".term_parent x JOIN " + s + ".term t ON t.id = x.term_id"
                + " JOIN " + s + ".term p ON p.id = x.parent_id",
                "trait", "SELECT t.trait_pk, t.page_id, t.resource_id, pt.uri, t.value_kind, vt.uri, t.object_page_id,"
                + " l.text, t.measurement, ut.uri, t.normal_measurement, nut.uri, sn.text, so.text, c.text,"
                + " me.text, r.text, t.sample_size, sx.uri, ls.uri, sm.uri FROM " + s + ".trait t"
                + " JOIN " + s + ".term pt ON pt.id = t.predicate_id"
                + " LEFT JOIN " + s + ".term vt ON vt.id = t.value_term_id"
                + " LEFT JOIN " + s + ".term ut ON ut.id = t.units_id"
                + " LEFT JOIN " + s + ".term nut ON nut.id = t.normal_units_id"
                + " LEFT JOIN " + s + ".term sx ON sx.id = t.sex_id"
                + " LEFT JOIN " + s + ".term ls ON ls.id = t.life_stage_id"
                + " LEFT JOIN " + s + ".term sm ON sm.id = t.statistical_method_id"
                + " LEFT JOIN " + s + ".literal l ON l.id = t.literal_id"
                + " LEFT JOIN " + s + ".subject_name sn ON sn.id = t.subject_name_id"
                + " LEFT JOIN " + s + ".source so ON so.id = t.source_id"
                + " LEFT JOIN " + s + ".citation c ON c.id = t.citation_id"
                + " LEFT JOIN " + s + ".method me ON me.id = t.method_id"
                + " LEFT JOIN " + s + ".remark r ON r.id = t.remark_id"
                + " WHERE t.trait_pk NOT IN ('" + TRICKY_PK + "', '" + FRACTION_PK + "')",
                "trait_person", "SELECT t.trait_pk, x.role, m.uri FROM " + s + ".trait_person x JOIN " + s
                + ".trait t ON t.id = x.trait_id JOIN " + s + ".term m ON m.id = x.term_id",
                "metadata", "SELECT m.metadata_pk, p.uri, m.value_kind, v.uri, l.text, m.measurement, u.uri,"
                + " m.normal_measurement, n.uri FROM " + s + ".metadata m JOIN " + s + ".term p ON p.id = m.predicate_id"
                + " LEFT JOIN " + s + ".term v ON v.id = m.value_term_id"
                + " LEFT JOIN " + s + ".literal l ON l.id = m.literal_id"
                + " LEFT JOIN " + s + ".term u ON u.id = m.units_id"
                + " LEFT JOIN " + s + ".term n ON n.id = m.normal_units_id",
                "trait_metadata", "SELECT t.trait_pk, m.metadata_pk, x.ordinal FROM " + s + ".trait_metadata x JOIN " + s
                + ".trait t ON t.id = x.trait_id JOIN " + s + ".metadata m ON m.id = x.metadata_id",
                "inferred", "SELECT x.page_id, t.trait_pk FROM " + s + ".inferred x JOIN " + s
                + ".trait t ON t.id = x.trait_id",
                "release", "SELECT name, snapshot, zenodo_record, licence FROM " + s + ".release");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // tests
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void load_matchesTheSeedColumnByColumn() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("csv"))).isZero();

            Map<String, String> loaded = tables(schemas.next());
            Map<String, String> seeded = tables(SEEDED);
            for (String table : loaded.keySet()) {
                assertThat(count("SELECT count(*) FROM (" + seeded.get(table) + ") s")).as(table).isPositive();
                assertThat(difference(loaded.get(table), seeded.get(table))).as("loaded, not seeded: " + table).isZero();
                assertThat(difference(seeded.get(table), loaded.get(table))).as("seeded, not loaded: " + table).isZero();
            }
            assertThat(count("SELECT count(*) FROM " + schemas.next() + ".trait")).isEqualTo(LOADED_TRAITS);
            assertThat(count("SELECT trait_count FROM " + schemas.next() + ".release")).isEqualTo(LOADED_TRAITS);
            assertThat(single("SELECT archive_md5 FROM " + schemas.next() + ".release")).isEqualTo(md5(archive()));
            assertThat(schemaExists(schemas.live())).isFalse();
            assertThat(count("SELECT count(*) FROM pg_tables WHERE schemaname = '" + schemas.next()
                    + "' AND tablename LIKE 'staging%'")).isZero();
            assertThat(count("SELECT count(*) FROM pg_constraint k JOIN pg_namespace n ON n.oid = k.connamespace"
                    + " WHERE n.nspname = '" + schemas.next() + "' AND k.contype = 'f'"))
                    .isEqualTo(count("SELECT count(*) FROM pg_constraint k JOIN pg_namespace n ON n.oid = k.connamespace"
                            + " WHERE n.nspname = '" + SEEDED + "' AND k.contype = 'f'"));
        });
    }

    /** Review Focus 2: quotes, commas, newlines, tabs and markup round-trip byte for byte; the name loses its markup. */
    @Test
    void textWithQuotesNewlinesAndMarkup_roundTrips() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("csv"))).isZero();

            String trait = schemas.next() + ".trait t";
            String where = " WHERE t.trait_pk = '" + TRICKY_PK + "'";
            String next = schemas.next();
            assertThat(single("SELECT l.text FROM " + trait + " JOIN " + next + ".literal l ON l.id = t.literal_id" + where))
                    .isEqualTo(TRICKY);
            assertThat(single("SELECT c.text FROM " + trait + " JOIN " + next + ".citation c ON c.id = t.citation_id"
                    + where)).isEqualTo(TRICKY);
            assertThat(single("SELECT r.text FROM " + trait + " JOIN " + next + ".remark r ON r.id = t.remark_id" + where))
                    .isEqualTo("line one\r\nline two\n\nline four");
            assertThat(single("SELECT s.text FROM " + trait + " JOIN " + next + ".source s ON s.id = t.source_id" + where))
                    .isEqualTo("https://example.org/r9?a=1,b=\"2\"");
            assertThat(single("SELECT n.text FROM " + trait + " JOIN " + next
                    + ".subject_name n ON n.id = t.subject_name_id" + where)).isEqualTo("Apis\tmellifera, \"honey\" bee");
            assertThat(single("SELECT value_kind FROM " + trait + where)).isEqualTo("L");
        });
    }

    /** EOL writes some normalised measurements as a fraction: the record is kept, with the fraction's decimal value. */
    @Test
    void fractionNormalMeasurement_isReadAsItsDecimalValue() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("csv"))).isZero();

            String where = " FROM " + schemas.next() + ".trait WHERE trait_pk = '" + FRACTION_PK + "'";
            assertThat(single("SELECT value_kind" + where)).isEqualTo("M");
            assertThat(single("SELECT measurement::text" + where)).isEqualTo("4288");
            assertThat(single("SELECT normal_measurement::text" + where)).isEqualTo("0.000000004288");
        });
    }

    @Test
    void eachRejection_isCountedByReason() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("csv"))).isZero();

            String report = report();
            for (TraitRejections.Reason reason : TraitRejections.Reason.values()) {
                assertThat(reportCount(report, reason.constraint())).as(reason.constraint()).isEqualTo(1);
            }
            for (TraitRejections.Change change : TraitRejections.Change.values()) {
                assertThat(reportCount(report, change.constraint())).as(change.constraint()).isEqualTo(1);
            }
            assertThat(report).contains("kind=gibberish").contains("position=first").contains("An entry without an id");
            assertThat(report).contains("X9-BAD").contains("R9-PK8").contains("metatrait-999").contains("r9-pk404");
            assertThat(reportCount(report, TraitRejections.Addition.ADDED_TERM.constraint())).isZero();
            assertThat(reportCount(report, TraitRejections.Addition.PLACEHOLDER_RESOURCE.constraint())).isZero();
            assertThat(reportCount(report, "traits.csv")).isEqualTo(LOADED_TRAITS + 7);
        });
    }

    /** Review Focus 1: a value term terms.csv lacks is added without a label and counted; the record is kept. */
    @Test
    void unknownValueTerm_isAddedLabelless_andCounted() throws Exception {
        inScratchSchemas(schemas -> {
            Path csv = fixture("csv");
            appendRow(csv, "traits.csv", Map.of("eol_pk", "R9-PK10", "page_id", "1045608", "resource_id", "452",
                    "predicate", FOSSIL_FIRST, "value_term", UNKNOWN_TERM, "literal", UNKNOWN_TERM));

            assertThat(load(schemas, csv)).isZero();

            String next = schemas.next();
            assertThat(single("SELECT coalesce(label, '(none)') || ' ' || coalesce(kind, '(none)') || ' ' || slug FROM "
                    + next + ".term WHERE uri = '" + UNKNOWN_TERM + "'"))
                    .isEqualTo("(none) (none) " + NamedValues.value(EolTermName.forUri(EolTermUri.of(UNKNOWN_TERM))));
            assertThat(single("SELECT v.uri FROM " + next + ".trait t JOIN " + next + ".term v ON v.id = t.value_term_id"
                    + " WHERE t.trait_pk = 'r9-pk10'")).isEqualTo(UNKNOWN_TERM);
            String report = report();
            assertThat(reportCount(report, TraitRejections.Addition.ADDED_TERM.constraint())).isEqualTo(1);
            assertThat(report).contains(UNKNOWN_TERM);
        });
    }

    /** A resource id resources.csv lacks gets a placeholder, so the record still names a source and links back. */
    @Test
    void unknownResource_getsAPlaceholder_andCounted() throws Exception {
        inScratchSchemas(schemas -> {
            Path csv = fixture("csv");
            appendRow(csv, "traits.csv", Map.of("eol_pk", "R9-PK11", "page_id", "1045608", "resource_id", "999999",
                    "predicate", FOSSIL_FIRST, "literal", "a text"));

            assertThat(load(schemas, csv)).isZero();

            assertThat(single("SELECT slug || ' | ' || title || ' | ' || partner_home || ' | ' || licence || ' | '"
                    + " || licence_origin FROM " + schemas.next() + ".resource WHERE id = 999999"))
                    .isEqualTo("resource-999999 | EOL resource 999999 | https://eol.org/resources/999999 | unknown | NONE");
            assertThat(reportCount(report(), TraitRejections.Addition.PLACEHOLDER_RESOURCE.constraint())).isEqualTo(1);
        });
    }

    /** Review Focus 5: one citation shared by many records is stored once. */
    @Test
    void sharedCitation_isStoredOnce() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("csv"))).isZero();

            String next = schemas.next();
            assertThat(count("SELECT count(*) FROM " + next + ".citation WHERE text = '" + PALEOBIOLOGY + "'"))
                    .isEqualTo(1);
            assertThat(count("SELECT count(*) FROM " + next + ".trait t JOIN " + next
                    + ".citation c ON c.id = t.citation_id WHERE c.text = '" + PALEOBIOLOGY + "'")).isGreaterThan(1);
            assertThat(count("SELECT count(*) FROM " + next + ".citation"))
                    .isEqualTo(count("SELECT count(DISTINCT text) FROM " + next + ".citation"));
        });
    }

    /** Review Focus 4: a broken header refuses before the database is touched; a failed check rolls next back. */
    @Test
    void failedLoad_leavesLiveUntouched() throws Exception {
        inScratchSchemas(schemas -> {
            Path csv = fixture("csv");
            assertThat(load(schemas, csv)).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(load(schemas, csv)).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(schemaExists(schemas.previous())).isTrue();
            long live = count("SELECT count(*) FROM " + schemas.live() + ".trait");

            Path broken = fixture("broken-header");
            Path traits = broken.resolve("traits.csv");
            String content = Files.readString(traits, StandardCharsets.UTF_8);
            Files.writeString(traits, content.replaceFirst("predicate", "predicat"), StandardCharsets.UTF_8);
            assertThat(load(schemas, broken)).isNotZero();
            assertThat(schemaExists(schemas.previous())).as("refused before the database was touched").isTrue();
            assertThat(schemaExists(schemas.next())).isFalse();

            Path duplicate = fixture("duplicate-pk");
            appendRow(duplicate, "traits.csv", Map.of("eol_pk", "R9-PK7", "page_id", "1045608", "resource_id", "452",
                    "predicate", FOSSIL_FIRST, "literal", "again"));
            assertThat(load(schemas, duplicate)).isNotZero();
            assertThat(schemaExists(schemas.next())).isFalse();
            assertThat(report()).containsPattern("(?m)^- TRAIT_PKS_UNIQUE: 1 \\(first: r9-pk7\\)");

            assertThat(count("SELECT count(*) FROM " + schemas.live() + ".trait")).isEqualTo(live);
            assertThat(count("SELECT count(*) FROM " + schemas.live() + ".release")).isEqualTo(1);
        });
    }

    @Test
    void promote_refusesUnfinishedNext() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(command("promote", schemas)).isNotZero();

            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA " + schemas.next());
                statement.execute("CREATE TABLE " + schemas.next() + ".release (name TEXT)");
            }
            assertThat(command("promote", schemas)).isNotZero();

            assertThat(schemaExists(schemas.live())).isFalse();
            assertThat(schemaExists(schemas.next())).isTrue();
        });
    }

    @Test
    void promote_thenRollback_restores() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, fixture("first"))).isZero();
            assertThat(command("promote", schemas)).isZero();
            Path second = fixture("second");
            appendRow(second, "traits.csv", Map.of("eol_pk", "R9-PK12", "page_id", "1045608", "resource_id", "452",
                    "predicate", FOSSIL_FIRST, "literal", "only in the second release"));
            assertThat(load(schemas, second)).isZero();
            assertThat(report()).containsPattern("(?m)^\\| records added \\| 1 \\| `r9-pk12` \\|");
            assertThat(command("promote", schemas)).isZero();
            assertThat(count("SELECT count(*) FROM " + schemas.live() + ".trait")).isEqualTo(LOADED_TRAITS + 1);

            assertThat(command("rollback", schemas)).isZero();

            assertThat(count("SELECT count(*) FROM " + schemas.live() + ".trait")).isEqualTo(LOADED_TRAITS);
            assertThat(count("SELECT count(*) FROM " + schemas.next() + ".trait")).isEqualTo(LOADED_TRAITS + 1);
            assertThat(schemaExists(schemas.previous())).isFalse();

            assertThat(command("promote", schemas)).isZero();
            assertThat(command("drop-previous", schemas)).isZero();
            assertThat(schemaExists(schemas.previous())).isFalse();
        });
    }

    @Test
    void md5Mismatch_refuses() throws Exception {
        inScratchSchemas(schemas -> {
            Path csv = fixture("csv");
            String wrong = "00000000000000000000000000000000";
            sourceLine(csv, "md5", wrong);

            assertThat(load(schemas, csv, wrong)).isNotZero();

            assertThat(schemaExists(schemas.next())).isFalse();
            assertThat(schemaExists(schemas.live())).isFalse();
        });
    }

    @Test
    void sourceTxtMd5Mismatch_refuses() throws Exception {
        inScratchSchemas(schemas -> {
            Path csv = fixture("csv");
            sourceLine(csv, "md5", "11111111111111111111111111111111");

            assertThat(load(schemas, csv)).isNotZero();

            assertThat(schemaExists(schemas.next())).isFalse();
            assertThat(schemaExists(schemas.live())).isFalse();
        });
    }
}
