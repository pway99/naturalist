package com.naturalist.eol.importer;

import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;
import com.naturalist.secrets.FileSecretProvider;
import com.naturalist.secrets.SecretName;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.commons.lang3.StringUtils;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Imports EOL's Dynamic Hierarchy into its own Postgres schema. A plain {@code main()}, run by hand against the local
 * database or, through an SSH tunnel, a deployment's. It reads a local archive and downloads nothing.
 *
 * <pre>
 * eol-importer load --archive &lt;eolDH32a.zip | extracted dir&gt; --version 3.2 --zenodo-record 18341714 --md5 &lt;md5&gt;
 * eol-importer promote
 * eol-importer drop-previous
 * eol-importer rollback
 * </pre>
 *
 * Every command takes {@code --schema} (default {@value #DEFAULT_SCHEMA}): the live schema, beside which {@code load}
 * builds {@code <schema>_next} and {@code promote} keeps {@code <schema>_previous}. {@code load} also takes
 * {@code --report-dir} (default {@value #DEFAULT_REPORT_DIR}).
 *
 * <p>{@code load} changes nothing live. The md5 and the header are checked before the database is touched. Then a
 * short transaction drops a leftover {@code next} and {@code previous} and commits, so the disk never holds three
 * releases at once. Then, in one transaction, it creates {@code next} from {@code schema/eol.sql}, streams the rows in,
 * checks the structure, writes the report and, last, the {@code release} row. A failure there rolls the transaction
 * back, so no {@code next} is left.
 *
 * <p>Connection settings are the system properties {@code naturalist.db.url} and {@code naturalist.db.username},
 * with no defaults, and the credential is the {@value #CREDENTIAL} file in {@code naturalist.secrets.directory}, as
 * the deployment initializer reads them (ADR-028).
 */
public final class EolImporter {

    static final String DEFAULT_SCHEMA = "eol_hierarchy";
    static final String DEFAULT_REPORT_DIR = "temp/eol-import";
    private static final String CREDENTIAL = "database-credential";

    private static final String LOAD = "load";
    private static final String PROMOTE = "promote";
    private static final String DROP_PREVIOUS = "drop-previous";
    private static final String ROLLBACK = "rollback";
    private static final Set<String> COMMANDS = Set.of(LOAD, PROMOTE, DROP_PREVIOUS, ROLLBACK);

    private static final String ARCHIVE = "--archive";
    private static final String VERSION = "--version";
    private static final String ZENODO_RECORD = "--zenodo-record";
    private static final String MD5 = "--md5";
    private static final String SCHEMA = "--schema";
    private static final String REPORT_DIR = "--report-dir";
    private static final Set<String> OPTIONS = Set.of(ARCHIVE, VERSION, ZENODO_RECORD, MD5, SCHEMA, REPORT_DIR);
    private static final List<String> LOAD_OPTIONS = List.of(ARCHIVE, VERSION, ZENODO_RECORD, MD5);

    private static final String USAGE = "usage: eol-importer load --archive <zip|dir> --version <v> --zenodo-record <id>"
            + " --md5 <md5> [--schema <name>] [--report-dir <dir>]\n"
            + "       eol-importer promote|drop-previous|rollback [--schema <name>]";

    private static final Observer observer = Observer.forClass(EolImporter.class);

    private EolImporter() {
    }

    public static void main(String[] args) {
        int status;
        try (HikariDataSource dataSource = dataSource()) {
            status = run(args, dataSource);
        }
        System.exit(status);
    }

    /** Runs one command against {@code dataSource}: 0 when it succeeded, 1 when it was refused or failed. */
    public static int run(String[] args, DataSource dataSource) {
        try {
            Invocation invocation = Invocation.parse(args);
            ImportSchemas schemas = new ImportSchemas(invocation.option(SCHEMA, DEFAULT_SCHEMA));
            switch (invocation.command()) {
                case LOAD -> load(invocation, schemas, dataSource);
                case PROMOTE -> new Promotion(dataSource, schemas).promote();
                case DROP_PREVIOUS -> new Promotion(dataSource, schemas).dropPrevious();
                default -> new Promotion(dataSource, schemas).rollback();
            }
            phase(invocation.command());
            return 0;
        } catch (RuntimeException e) {
            observer.noticeError("run", "commandRun", e, Handling.SWALLOWED);
            System.err.println("eol-importer: " + e.getMessage());
            return 1;
        }
    }

    /** A parsed command line: the command, then {@code --option value} pairs. */
    record Invocation(String command, Map<String, String> options) {

        static Invocation parse(String[] args) {
            String command = args == null || args.length == 0 ? null : args[0];
            Map<String, String> options = new LinkedHashMap<>();
            List<String> problems = new ArrayList<>();
            for (int i = 1; args != null && i < args.length; i += 2) {
                if (!OPTIONS.contains(args[i])) {
                    problems.add("unknown option " + args[i]);
                } else if (i + 1 >= args.length || StringUtils.isBlank(args[i + 1])) {
                    problems.add(args[i] + " needs a value");
                } else {
                    options.put(args[i], args[i + 1]);
                }
            }
            if (LOAD.equals(command)) {
                for (String required : LOAD_OPTIONS) {
                    if (!options.containsKey(required)) {
                        problems.add(LOAD + " needs " + required);
                    }
                }
            }
            observer.state("parse", s -> s
                    .isTrue(command != null && COMMANDS.contains(command), "knownCommand")
                    .isTrue(problems.isEmpty(), "wellFormedOptions"))
                    .throwWhenInvalid(() -> new IllegalArgumentException(
                            (problems.isEmpty() ? "unknown command " + command : String.join("; ", problems)) + "\n" + USAGE));
            return new Invocation(command, options);
        }

        String option(String name, String fallback) {
            return options.getOrDefault(name, fallback);
        }
    }

    private static void load(Invocation invocation, ImportSchemas schemas, DataSource dataSource) {
        MethodObserver methodObserver = observer.forMethod("load");
        String version = invocation.option(VERSION, null);
        String expectedMd5 = invocation.option(MD5, null);
        EolReleaseName releaseName = EolReleaseName.forVersion(version);
        methodObserver.state(s -> s
                .entityName(releaseName, "releaseName"))
                .throwWhenInvalid();
        ImportReport report = new ImportReport(schemas, Path.of(invocation.option(REPORT_DIR, DEFAULT_REPORT_DIR)));
        StagingLoad staging = new StagingLoad(schemas);
        StructureChecks checks = new StructureChecks(schemas);
        String next = schemas.next();

        try (DhArchive archive = DhArchive.open(Path.of(invocation.option(ARCHIVE, null)))) {
            String md5 = archive.md5();
            methodObserver.state(s -> s
                    .isTrue(md5.equalsIgnoreCase(expectedMd5), "md5Matches"))
                    .throwWhenInvalid(() -> new IllegalArgumentException("The archive's md5 is " + md5 + ", not "
                            + expectedMd5 + ": check it against the Zenodo record. Nothing was changed."));
            ImportReport.Release release = new ImportReport.Release(version, invocation.option(ZENODO_RECORD, null), md5,
                    invocation.option(ARCHIVE, null));
            try (BufferedReader taxa = archive.taxa(); Connection connection = dataSource.getConnection()) {
                DhColumns columns = DhColumns.of(taxa.readLine());
                phase("archive-checked");
                connection.setAutoCommit(false);
                try (Statement statement = connection.createStatement()) {
                    statement.execute("DROP SCHEMA IF EXISTS " + schemas.previous() + " CASCADE");
                    statement.execute("DROP SCHEMA IF EXISTS " + next + " CASCADE");
                }
                connection.commit();
                phase("leftovers-dropped");
                try (Statement statement = connection.createStatement()) {
                    statement.execute("CREATE SCHEMA " + next);
                    statement.execute("SET LOCAL search_path TO " + next);
                    staging.createTables(statement);

                    StagingLoad.Tally tally = staging.copy(connection, taxa, columns);
                    phase("rows-copied");
                    staging.insertKeyed(statement);
                    staging.createIndexes(statement, false);
                    phase("rows-inserted");

                    List<StructureChecks.Failure> failures = checks.check(statement);
                    Path written = report.write(statement, release, tally, failures);
                    System.out.println("Report: " + written);
                    methodObserver.state(s -> {
                        for (StructureChecks.Check check : StructureChecks.Check.values()) {
                            s.isTrue(failures.stream().noneMatch(f -> f.check() == check), check.constraint());
                        }
                    }).throwWhenInvalid(() -> new IllegalStateException("The release fails its structure checks, so"
                            + " nothing was loaded or promoted: " + String.join("; ",
                            failures.stream().map(StructureChecks.Failure::describe).toList()) + ". Report: " + written));
                    phase("structure-checked");

                    staging.createIndexes(statement, true);
                    staging.dropStaging(statement);
                    insertRelease(connection, next, releaseName, release);
                }
                connection.commit();
                System.out.println("Loaded " + version + " into " + next + ". Read the report, then promote.");
            }
        } catch (SQLException e) {
            methodObserver.noticeError("sqlLoad", e, Handling.WRAPPED);
            throw new IllegalStateException("Loading into " + next + " failed, and was rolled back: " + e.getMessage(), e);
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Reading the archive failed; nothing was changed", e);
        }
    }

    /** Written last, so a {@code next} with a release row is a finished load: {@link Promotion} checks for it. */
    private static void insertRelease(Connection connection, String next, EolReleaseName releaseName,
                                      ImportReport.Release release) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO " + next + ".release (name, version,"
                     + " zenodo_record, archive_md5, imported_at, taxon_count, synonym_count)"
                     + " SELECT ?, ?, ?, ?, now(), (SELECT count(*) FROM " + next + ".taxon),"
                     + " (SELECT count(*) FROM " + next + ".synonym)")) {
            insert.setString(1, NamedValues.value(releaseName));
            insert.setString(2, release.version());
            insert.setString(3, release.zenodoRecord());
            insert.setString(4, release.md5());
            insert.executeUpdate();
        }
    }

    /** Counts a finished phase ({@code eol.import.phase}, tagged {@code phase}) and says so on the console. */
    private static void phase(String phase) {
        Metric.counter("eol.import.phase").tag("phase", phase).incrementCounter();
        System.out.println("eol-importer: " + phase);
    }

    private static HikariDataSource dataSource() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(requiredProperty("naturalist.db.url"));
        config.setUsername(requiredProperty("naturalist.db.username"));
        config.setPassword(new FileSecretProvider(Path.of(requiredProperty("naturalist.secrets.directory")))
                .require(SecretName.of(CREDENTIAL)).value());
        config.setMaximumPoolSize(2);
        config.setPoolName("eol-importer");
        return new HikariDataSource(config);
    }

    private static String requiredProperty(String name) {
        String value = System.getProperty(name);
        observer.state("requiredProperty", s -> s
                .notBlank(value, name))
                .throwWhenInvalid(() -> new IllegalStateException("System property " + name + " must be set"));
        return value;
    }
}
