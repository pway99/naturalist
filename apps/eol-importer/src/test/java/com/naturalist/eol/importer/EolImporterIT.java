package com.naturalist.eol.importer;

import com.naturalist.persistence.test.RdbmsDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.postgresql.PGStatement;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The importer against the standing test database, in scratch schemas {@code eol_it_<8 letters>} and its
 * {@code _next} / {@code _previous}, which every test drops in a {@code finally}. It reads {@code eol_hierarchy}, which
 * the seeder wrote from the same slice, and never writes it.
 */
class EolImporterIT {

    private static final String APIS_MELLIFERA = "EOL-000001071526";
    private static final String APIS_MELLIFERA_PAGE = "1045608";
    private static final String METAZOA = "EOL-000000541397";
    private static final String LIFE = "EOL-000000000001";
    private static final String ANIMALIA_SYNONYM = "SYN-000001680935";

    private static final String TAXON_COLUMNS = "t.taxon_id, p.taxon_id AS parent, t.scientific_name, t.canonical_name,"
            + " t.authorship, t.rank, t.page_id, t.landmark, t.dataset_id, t.source, t.further_information, t.match_key";
    private static final String SYNONYM_COLUMNS = "s.synonym_id, a.taxon_id AS accepted, s.scientific_name,"
            + " s.canonical_name, s.authorship, s.rank, s.dataset_id, s.source, s.further_information, s.match_key";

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
        ImportSchemas schemas = new ImportSchemas("eol_it_" + letters);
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

    private static List<String> resourceLines(String resource) throws IOException {
        try (InputStream in = EolImporterIT.class.getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    /** The slice's raw DH rows, then one row per rejection, under the slice's (shuffled) header. */
    private static List<String> combinedFixture() throws IOException {
        List<String> lines = new ArrayList<>(resourceLines("/dh-fixture/taxon.tsv"));
        List<String> rejections = resourceLines("/dh-fixture/rejections.tsv");
        assertThat(rejections.get(0)).isEqualTo(lines.get(0));
        lines.addAll(rejections.subList(1, rejections.size()));
        return lines;
    }

    private static int column(List<String> lines, String name) {
        return Arrays.asList(lines.get(0).split("\t", -1)).indexOf(name);
    }

    /** {@code lines} with the row of {@code taxonId} given {@code value} in column {@code name}. */
    private static List<String> withCell(List<String> lines, String taxonId, String name, String value) {
        int idColumn = column(lines, "taxonID");
        int changed = column(lines, name);
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            String[] cells = line.split("\t", -1);
            if (cells[idColumn].equals(taxonId)) {
                cells[changed] = value;
                line = String.join("\t", cells);
            }
            result.add(line);
        }
        return result;
    }

    /** The cell of column {@code name} in the row of {@code taxonId}. */
    private static String cellOf(List<String> lines, String taxonId, String name) {
        int idColumn = column(lines, "taxonID");
        for (String line : lines) {
            String[] cells = line.split("\t", -1);
            if (cells[idColumn].equals(taxonId)) {
                return cells[column(lines, name)];
            }
        }
        throw new AssertionError("no row " + taxonId);
    }

    /** A row under the fixture's header, blank in every column {@code values} does not name. */
    private static String row(List<String> lines, Map<String, String> values) {
        String[] header = lines.get(0).split("\t", -1);
        String[] cells = new String[header.length];
        for (int i = 0; i < header.length; i++) {
            cells[i] = values.getOrDefault(header[i], "");
        }
        return String.join("\t", cells);
    }

    private static String cycleRow(List<String> lines, String taxonId, String parent, String name) {
        return row(lines, Map.of("taxonID", taxonId, "parentNameUsageID", parent, "scientificName", name,
                "canonicalName", name, "taxonRank", "genus", "taxonomicStatus", "accepted", "datasetID", "patch3.2",
                "source", "hand:2"));
    }

    private Path zip(String name, List<String> lines) throws IOException {
        Path archive = temp.resolve(name + ".zip");
        try (OutputStream out = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("dh-" + name + "/taxon.tsv"));
            zip.write((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return archive;
    }

    private Path directory(String name, List<String> lines) throws IOException {
        Path directory = Files.createDirectories(temp.resolve(name));
        Files.writeString(directory.resolve("taxon.tsv"), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        return directory;
    }

    private static String md5(Path file) throws IOException, NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(Files.readAllBytes(file)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // running the importer
    // ---------------------------------------------------------------------------------------------------------------

    private int load(ImportSchemas schemas, Path archive, String md5, String version) {
        return EolImporter.run(new String[]{"load", "--archive", archive.toString(), "--version", version,
                "--zenodo-record", "18341714", "--md5", md5, "--schema", schemas.live(),
                "--report-dir", temp.resolve("reports").toString()}, dataSource);
    }

    private int load(ImportSchemas schemas, Path archive, String version) throws Exception {
        Path md5Source = Files.isDirectory(archive) ? archive.resolve("taxon.tsv") : archive;
        return load(schemas, archive, md5(md5Source), version);
    }

    private int command(String command, ImportSchemas schemas) {
        return EolImporter.run(new String[]{command, "--schema", schemas.live()}, dataSource);
    }

    private String report(String version) throws IOException {
        return Files.readString(temp.resolve("reports").resolve(version + "-report.md"), StandardCharsets.UTF_8);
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

    private boolean schemaExists(String schema) throws SQLException {
        return count("SELECT count(*) FROM pg_namespace WHERE nspname = '" + schema + "'") > 0;
    }

    private String single(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getString(1);
        }
    }

    private static String taxa(String schema) {
        return "SELECT " + TAXON_COLUMNS + " FROM " + schema + ".taxon t LEFT JOIN " + schema
                + ".taxon p ON p.id = t.parent_id";
    }

    /** The seeded synonyms that are raw DH rows: the slice adds one invented, test-only synonym the DH lacks. */
    private static String synonyms(String schema) {
        return "SELECT " + SYNONYM_COLUMNS + " FROM " + schema + ".synonym s JOIN " + schema
                + ".taxon a ON a.id = s.accepted_id WHERE s.dataset_id <> 'test-only'";
    }

    private long difference(String left, String right) throws SQLException {
        return count("SELECT count(*) FROM (" + left + " EXCEPT " + right + ") d");
    }

    private String parentOfApisMellifera(String schema) throws SQLException {
        return single("SELECT p.taxon_id FROM " + schema + ".taxon t JOIN " + schema
                + ".taxon p ON p.id = t.parent_id WHERE t.page_id = " + APIS_MELLIFERA_PAGE);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // tests
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void load_thenPromote_matchesTheSeededSchema() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, zip("slice", combinedFixture()), "3.2")).isZero();
            assertThat(command("promote", schemas)).isZero();

            String it = schemas.live();
            assertThat(count("SELECT count(*) FROM " + it + ".taxon")).isEqualTo(164);
            assertThat(difference(taxa(it), taxa("eol_hierarchy"))).isZero();
            assertThat(difference(taxa("eol_hierarchy"), taxa(it))).isZero();
            assertThat(count("SELECT count(*) FROM " + it + ".synonym")).isEqualTo(7);
            assertThat(difference(synonyms(it), synonyms("eol_hierarchy"))).isZero();
            assertThat(difference(synonyms("eol_hierarchy"), synonyms(it))).isZero();
            assertThat(single("SELECT version || ' ' || zenodo_record || ' ' || name FROM " + it + ".release"))
                    .isEqualTo("3.2 18341714 dh-3-2");
            assertThat(count("SELECT taxon_count FROM " + it + ".release")).isEqualTo(164);
            assertThat(count("SELECT synonym_count FROM " + it + ".release")).isEqualTo(7);
            assertThat(schemaExists(schemas.next())).isFalse();
        });
    }

    @Test
    void load_countsEveryRejection() throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = combinedFixture();
            assertThat(load(schemas, zip("slice", fixture), "3.2")).isZero();

            String report = report("3.2");
            for (DhRowCheck.Rejection rejection : DhRowCheck.Rejection.values()) {
                assertThat(Pattern.compile("^\\| " + rejection.name() + " \\| 1 \\|", Pattern.MULTILINE)
                        .matcher(report).results().count()).as(rejection.name()).isEqualTo(1);
            }
            long accepted = statusCount(report, "accepted");
            long synonym = statusCount(report, "synonym");
            long rejected = statusCount(report, "rejected");
            assertThat(accepted).isEqualTo(164);
            assertThat(synonym).isEqualTo(7);
            assertThat(accepted + synonym + rejected).isEqualTo(fixture.size() - 1);
            assertThat(report).contains("| HYBRID_SIGN | 1 |").contains("| PARENTHESISED_AUTHOR | 1 |");
            assertThat(schemaExists(schemas.live())).isFalse();
        });
    }

    private static long statusCount(String report, String status) {
        Matcher matcher = Pattern.compile("^\\| " + status + " \\| (\\d+) \\|", Pattern.MULTILINE).matcher(report);
        assertThat(matcher.find()).as(status).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    void load_refusesAWrongMd5() throws Exception {
        inScratchSchemas(schemas -> {
            assertThat(load(schemas, zip("slice", combinedFixture()), "00000000000000000000000000000000", "3.2"))
                    .isNotZero();

            assertThat(schemaExists(schemas.live())).isFalse();
            assertThat(command("promote", schemas)).isNotZero();
            assertThat(schemaExists(schemas.live())).isFalse();
        });
    }

    /** A fixture that breaks one structure check, and the check its report must name. */
    enum Broken {
        CYCLE(StructureChecks.Check.LINEAGES_REACH_ROOT) {
        @Override
        List<String> fixture(List<String> lines) {
            List<String> broken = new ArrayList<>(lines);
            broken.add(cycleRow(lines, "EOL-000009100001", "EOL-000009100002", "Ouroboros"));
            broken.add(cycleRow(lines, "EOL-000009100002", "EOL-000009100001", "Serpens"));
            return broken;
        }
    },
        ROOT_REMOVED(StructureChecks.Check.SINGLE_ROOT) {
            @Override
            List<String> fixture(List<String> lines) {
                int idColumn = column(lines, "taxonID");
                return lines.stream().filter(line -> !LIFE.equals(line.split("\t", -1)[idColumn])).toList();
            }
        },
        PARENT_MISSING(StructureChecks.Check.PARENTS_EXIST) {
            @Override
            List<String> fixture(List<String> lines) {
                return withCell(lines, APIS_MELLIFERA, "parentNameUsageID", "EOL-000009999998");
            }
        },
        ACCEPTED_TAXON_MISSING(StructureChecks.Check.ACCEPTED_TAXA_EXIST) {
            @Override
            List<String> fixture(List<String> lines) {
                return withCell(lines, ANIMALIA_SYNONYM, "acceptedNameUsageID", "EOL-000009999999");
            }
        },
        PAGE_ID_SHARED(StructureChecks.Check.PAGE_IDS_UNIQUE) {
            @Override
            List<String> fixture(List<String> lines) {
                return withCell(lines, APIS_MELLIFERA, "eolID", cellOf(lines, METAZOA, "eolID"));
            }
        };

        private final StructureChecks.Check check;

        Broken(StructureChecks.Check check) {
            this.check = check;
        }

        abstract List<String> fixture(List<String> lines);
    }

    @ParameterizedTest
    @EnumSource(Broken.class)
    void load_refusesABrokenStructure(Broken broken) throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = broken.fixture(combinedFixture());

            assertThat(load(schemas, zip("broken", fixture), "3.2")).isNotZero();

            assertThat(schemaExists(schemas.live())).isFalse();
            assertThat(schemaExists(schemas.next())).isFalse();
            assertThat(command("promote", schemas)).isNotZero();
            assertThat(schemaExists(schemas.live())).isFalse();
            assertThat(report("3.2")).containsPattern("(?m)^- " + broken.check.name() + ": ");
        });
    }

    /** Design step 1: the leftover schemas are dropped and committed before the load, so disk never holds three releases. */
    @Test
    void failedLoad_hasDroppedTheLeftoverPrevious_andLeavesNoNext() throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = combinedFixture();
            assertThat(load(schemas, zip("slice", fixture), "3.2")).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(load(schemas, zip("again", fixture), "3.3")).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(schemaExists(schemas.previous())).isTrue();

            assertThat(load(schemas, zip("cycle", Broken.CYCLE.fixture(fixture)), "3.4")).isNotZero();

            assertThat(schemaExists(schemas.previous())).isFalse();
            assertThat(schemaExists(schemas.next())).isFalse();
            assertThat(single("SELECT version FROM " + schemas.live() + ".release")).isEqualTo("3.3");
        });
    }

    /** Review Focus 5: a pooled connection's server-prepared lineage statement reads the promoted tables. */
    @Test
    void promote_pooledConnectionSeesTheNewTables() throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = combinedFixture();
            assertThat(load(schemas, zip("slice", fixture), "3.2")).isZero();
            assertThat(command("promote", schemas)).isZero();
            String originalParent = parentOfApisMellifera(schemas.live());

            String lineage = "WITH RECURSIVE up (id, parent_id, taxon_id, depth) AS ("
                    + " SELECT id, parent_id, taxon_id, 0 FROM " + schemas.live() + ".taxon WHERE page_id = ?"
                    + " UNION ALL SELECT t.id, t.parent_id, t.taxon_id, u.depth + 1 FROM " + schemas.live() + ".taxon t"
                    + " JOIN up u ON t.id = u.parent_id WHERE u.depth < 200)"
                    + " SELECT taxon_id FROM up ORDER BY depth";
            try (Connection pooled = dataSource.getConnection(); PreparedStatement statement = pooled.prepareStatement(lineage)) {
                statement.unwrap(PGStatement.class).setPrepareThreshold(1);
                statement.setLong(1, Long.parseLong(APIS_MELLIFERA_PAGE));
                for (int i = 0; i < 3; i++) {
                    assertThat(parentIn(statement)).isEqualTo(originalParent);
                }

                List<String> reparented = withCell(fixture, APIS_MELLIFERA, "parentNameUsageID", METAZOA);
                assertThat(load(schemas, zip("reparented", reparented), "3.3")).isZero();
                assertThat(command("promote", schemas)).isZero();

                assertThat(parentIn(statement)).isEqualTo(METAZOA.toLowerCase());
            }
        });
    }

    private static String parentIn(PreparedStatement statement) throws SQLException {
        try (ResultSet rows = statement.executeQuery()) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

    @Test
    void rollback_restoresThePreviousRelease() throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = combinedFixture();
            assertThat(load(schemas, directory("slice", fixture), "3.2")).isZero();
            assertThat(command("promote", schemas)).isZero();
            String originalParent = parentOfApisMellifera(schemas.live());
            List<String> reparented = withCell(fixture, APIS_MELLIFERA, "parentNameUsageID", METAZOA);
            assertThat(load(schemas, directory("reparented", reparented), "3.3")).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(parentOfApisMellifera(schemas.live())).isEqualTo(METAZOA.toLowerCase());

            assertThat(command("rollback", schemas)).isZero();

            assertThat(single("SELECT version FROM " + schemas.live() + ".release")).isEqualTo("3.2");
            assertThat(parentOfApisMellifera(schemas.live())).isEqualTo(originalParent);
            assertThat(schemaExists(schemas.previous())).isFalse();
            assertThat(single("SELECT version FROM " + schemas.next() + ".release")).isEqualTo("3.3");
        });
    }

    @Test
    void dropPrevious_removesIt() throws Exception {
        inScratchSchemas(schemas -> {
            List<String> fixture = combinedFixture();
            assertThat(load(schemas, zip("slice", fixture), "3.2")).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(load(schemas, zip("again", fixture), "3.3")).isZero();
            assertThat(command("promote", schemas)).isZero();
            assertThat(schemaExists(schemas.previous())).isTrue();

            assertThat(command("drop-previous", schemas)).isZero();

            assertThat(schemaExists(schemas.previous())).isFalse();
            assertThat(single("SELECT version FROM " + schemas.live() + ".release")).isEqualTo("3.3");
            assertThat(command("drop-previous", schemas)).isNotZero();
        });
    }
}
