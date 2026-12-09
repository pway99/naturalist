package com.naturalist.eol.importer.traits;

import com.naturalist.authority.eol.traits.EolLicence;
import com.naturalist.authority.eol.traits.EolTraitReleaseName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.eol.importer.ArchiveDigest;
import com.naturalist.eol.importer.EolImporter;
import com.naturalist.eol.importer.ImportSchemas;
import com.naturalist.eol.importer.Invocation;
import com.naturalist.eol.importer.Promotion;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The {@code traits} command family of {@link EolImporter}: loads a TraitBank release from the CSV set the export
 * step wrote (apps/eol-importer/src/main/neo4j/README.md) into its own Postgres schema, and swaps it into place.
 *
 * <pre>
 * eol-importer traits load --archive &lt;the file downloaded from Zenodo&gt; --md5 &lt;its md5 on Zenodo&gt;
 *                          --dir &lt;CSV set&gt; --snapshot 2026-06-26 --zenodo-record 22927080
 *                          --resources &lt;EOL's resources.json&gt; [--licences &lt;licences.tsv&gt;]
 *                          [--release-licence cc-by-4.0] [--schema eol_traits] [--report-dir temp/eol-import]
 * eol-importer traits promote | rollback | drop-previous [--schema eol_traits]
 * </pre>
 *
 * <p>{@code load} changes nothing live. Before the database is touched it checks every CSV header, the resource list
 * and licences file, the snapshot and md5 that {@code source.txt} names against {@code --snapshot} and {@code --md5},
 * and the archive's md5 against {@code --md5}. Then a short transaction drops a leftover {@code next} and
 * {@code previous} and commits. Then, in one transaction, it creates {@code next} from
 * {@code schema/eol-traits.sql}, stages and resolves the rows ({@link TraitStagingLoad}), checks the structure, writes
 * the report and, last, the {@code release} row. A failure there rolls the transaction back, so no {@code next} is
 * left. {@code promote}, {@code rollback} and {@code drop-previous} are the hierarchy's {@link Promotion}, on the
 * traits schema.
 */
public final class EolTraitsImporter {

    public static final String DEFAULT_SCHEMA = "eol_traits";
    static final String DEFAULT_REPORT_DIR = "temp/eol-import";
    private static final int MAX_ZENODO_RECORD = 16;

    private static final String LOAD = "load";
    private static final String PROMOTE = "promote";
    private static final String DROP_PREVIOUS = "drop-previous";
    private static final String ROLLBACK = "rollback";
    private static final Set<String> COMMANDS = Set.of(LOAD, PROMOTE, DROP_PREVIOUS, ROLLBACK);

    private static final String ARCHIVE = "--archive";
    private static final String MD5 = "--md5";
    private static final String DIR = "--dir";
    private static final String SNAPSHOT = "--snapshot";
    private static final String ZENODO_RECORD = "--zenodo-record";
    private static final String RESOURCES = "--resources";
    private static final String LICENCES = "--licences";
    private static final String RELEASE_LICENCE = "--release-licence";
    private static final String SCHEMA = "--schema";
    private static final String REPORT_DIR = "--report-dir";
    private static final Set<String> OPTIONS = Set.of(ARCHIVE, MD5, DIR, SNAPSHOT, ZENODO_RECORD, RESOURCES, LICENCES,
            RELEASE_LICENCE, SCHEMA, REPORT_DIR);
    private static final Map<String, List<String>> REQUIRED = Map.of(LOAD,
            List.of(ARCHIVE, MD5, DIR, SNAPSHOT, ZENODO_RECORD, RESOURCES));

    public static final String USAGE = "       eol-importer traits load --archive <file> --md5 <md5> --dir <csv set>"
            + " --snapshot <yyyy-mm-dd> --zenodo-record <id> --resources <resources.json> [--licences <licences.tsv>]"
            + " [--release-licence <id>] [--schema <name>] [--report-dir <dir>]\n"
            + "       eol-importer traits promote|drop-previous|rollback [--schema <name>]";

    private static final Observer observer = Observer.forClass(EolTraitsImporter.class);

    private EolTraitsImporter() {
    }

    /** Runs one {@code traits} command (its arguments after {@code traits}); returns the command it ran. */
    public static String run(List<String> args, DataSource dataSource) {
        Invocation invocation = Invocation.parse(args, COMMANDS, OPTIONS, REQUIRED, "usage:\n" + USAGE);
        ImportSchemas schemas = new ImportSchemas(invocation.option(SCHEMA, DEFAULT_SCHEMA));
        switch (invocation.command()) {
            case LOAD -> load(invocation, schemas, dataSource);
            case PROMOTE -> new Promotion(dataSource, schemas).promote();
            case DROP_PREVIOUS -> new Promotion(dataSource, schemas).dropPrevious();
            default -> new Promotion(dataSource, schemas).rollback();
        }
        return invocation.command();
    }

    private static void load(Invocation invocation, ImportSchemas schemas, DataSource dataSource) {
        MethodObserver methodObserver = observer.forMethod("load");
        String expectedMd5 = invocation.option(MD5, "");
        String zenodoRecord = invocation.option(ZENODO_RECORD, "");
        String releaseLicence = invocation.option(RELEASE_LICENCE, null);
        LocalDate snapshot = date(invocation.option(SNAPSHOT, ""));
        EolTraitReleaseName releaseName = snapshot == null ? null : EolTraitReleaseName.forSnapshot(snapshot);
        Path archive = Path.of(invocation.option(ARCHIVE, ""));
        Path directory = Path.of(invocation.option(DIR, ""));
        methodObserver.state(s -> s
                .notNull(snapshot, "snapshotIsADate")
                .maxLength(zenodoRecord, MAX_ZENODO_RECORD, "zenodoRecord")
                .isTrue(releaseLicence == null || EolLicence.of(releaseLicence).isValid(), "releaseLicence")
                .isTrue(Files.isRegularFile(archive), "archiveIsAFile"))
                .throwWhenInvalid(() -> new IllegalArgumentException("traits load needs --snapshot as yyyy-mm-dd, a"
                        + " --zenodo-record of at most " + MAX_ZENODO_RECORD + " characters, a --release-licence such"
                        + " as cc-by-4.0, and an --archive file. Nothing was changed."));
        methodObserver.entityName(releaseName, "releaseName")
                .throwWhenInvalid();

        TraitCsvSet csv = TraitCsvSet.open(directory);
        String licencesOption = invocation.option(LICENCES, null);
        TraitRejections tally = new TraitRejections();
        TraitResources resources = TraitResources.read(Path.of(invocation.option(RESOURCES, "")),
                licencesOption == null ? null : Path.of(licencesOption), tally);
        String sourceMd5 = csv.source().get("md5");
        String sourceSnapshot = csv.source().get("snapshot");
        methodObserver.state(s -> s
                .isTrue(expectedMd5.equalsIgnoreCase(sourceMd5), "sourceMd5Matches")
                .isTrue(sourceSnapshot == null || sourceSnapshot.equals(snapshot.toString()), "sourceSnapshotMatches"))
                .throwWhenInvalid(() -> new IllegalArgumentException("The CSV set's source.txt names md5 " + sourceMd5
                        + " and snapshot " + sourceSnapshot + ", not " + expectedMd5 + " and " + snapshot + ": it was"
                        + " exported from another archive. Nothing was changed."));
        String md5 = ArchiveDigest.md5(archive);
        methodObserver.state(s -> s
                .isTrue(md5.equalsIgnoreCase(expectedMd5), "md5Matches"))
                .throwWhenInvalid(() -> new IllegalArgumentException("The archive's md5 is " + md5 + ", not "
                        + expectedMd5 + ": check it against the Zenodo record. Nothing was changed."));
        EolImporter.phase("traits-archive-checked");

        TraitImportReport.Release release = new TraitImportReport.Release(NamedValues.value(releaseName),
                snapshot.toString(), zenodoRecord, md5, archive.toString(), directory.toString(), releaseLicence);
        TraitImportReport report = new TraitImportReport(schemas,
                Path.of(invocation.option(REPORT_DIR, DEFAULT_REPORT_DIR)));
        TraitStagingLoad staging = new TraitStagingLoad(schemas);
        TraitStructureChecks checks = new TraitStructureChecks(schemas);
        String next = schemas.next();
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schemas.previous() + " CASCADE");
                statement.execute("DROP SCHEMA IF EXISTS " + next + " CASCADE");
            }
            connection.commit();
            EolImporter.phase("traits-leftovers-dropped");
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA " + next);
                statement.execute("SET LOCAL search_path TO " + next);
                // The server's own memory settings stand: the database runs capped (compose.yaml, 512 MB), and
                // raising work_mem for a 23M-row GROUP BY got Postgres killed. Big sorts spill to disk instead.
                staging.createTables(statement);

                staging.stage(connection, csv, resources, tally);
                EolImporter.phase("traits-rows-staged");
                List<TraitStructureChecks.Failure> failures = new ArrayList<>(checks.beforeInsert(statement));
                if (failures.isEmpty()) {
                    staging.insertKeyed(connection, statement, resources, tally);
                    failures.addAll(checks.afterInsert(statement));
                    EolImporter.phase("traits-rows-inserted");
                }

                Path written = report.write(statement, release, csv.source(), tally, failures);
                System.out.println("Report: " + written);
                methodObserver.state(s -> {
                    for (TraitStructureChecks.Check check : TraitStructureChecks.Check.values()) {
                        s.isTrue(failures.stream().noneMatch(f -> f.check() == check), check.constraint());
                    }
                }).throwWhenInvalid(() -> new IllegalStateException("The release fails its structure checks, so"
                        + " nothing was loaded or promoted: " + String.join("; ",
                        failures.stream().map(TraitStructureChecks.Failure::describe).toList()) + ". Report: " + written));
                EolImporter.phase("traits-structure-checked");

                staging.finish(statement);
                insertRelease(connection, next, release, snapshot);
            }
            connection.commit();
            System.out.println("Loaded " + release.name() + " into " + next + ". Read the report, then promote.");
        } catch (SQLException e) {
            methodObserver.noticeError("sqlLoad", e, Handling.WRAPPED);
            throw new IllegalStateException("Loading into " + next + " failed, and was rolled back: " + e.getMessage(), e);
        }
    }

    private static @Nullable LocalDate date(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            // A refusal, not a failure: load observes the null as snapshotIsADate and refuses.
            return null;
        }
    }

    /** Written last, so a {@code next} with a release row is a finished load: {@link Promotion} checks for it. */
    private static void insertRelease(Connection connection, String next, TraitImportReport.Release release,
                                      LocalDate snapshot) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO " + next + ".release (name, snapshot,"
                     + " zenodo_record, archive_md5, licence, imported_at, trait_count, metadata_count, inferred_count,"
                     + " resource_count) SELECT ?, ?, ?, ?, ?, now(), (SELECT count(*) FROM " + next + ".trait),"
                     + " (SELECT count(*) FROM " + next + ".metadata), (SELECT count(*) FROM " + next + ".inferred),"
                     + " (SELECT count(DISTINCT resource_id) FROM " + next + ".trait)")) {
            insert.setString(1, release.name());
            insert.setObject(2, snapshot);
            insert.setString(3, release.zenodoRecord());
            insert.setString(4, release.md5());
            insert.setString(5, release.licence());
            insert.executeUpdate();
        }
    }
}
