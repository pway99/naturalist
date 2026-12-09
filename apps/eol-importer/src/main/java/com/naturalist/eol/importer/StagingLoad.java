package com.naturalist.eol.importer;

import com.naturalist.authority.eol.hierarchy.EolSearchName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds a release's tables in the {@code next} schema: the tables of {@code schema/eol.sql} without their indexes,
 * then the rows, streamed from the archive with {@code COPY} into two unkeyed {@code UNLOGGED} staging tables (text
 * ids, in batches, never the whole file in memory), then the keyed insert that resolves {@code parent_id} and
 * {@code accepted_id} by join, then the indexes. Every rejected row is counted by reason, and its first lines are kept
 * for the report. Runs inside the caller's transaction and commits nothing.
 */
public final class StagingLoad {

    static final String DDL = "schema/eol.sql";

    /** Rows per {@code COPY} batch, per table. */
    private static final int BATCH = 20_000;
    private static final long PROGRESS_EVERY = 500_000;
    private static final int EXAMPLES = 5;

    private static final Observer observer = Observer.forClass(StagingLoad.class);

    private final String schema;

    public StagingLoad(ImportSchemas schemas) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas"))
                .throwWhenInvalid();
        this.schema = schemas.next();
    }

    /** What reading the file found: rows by what they are, rejections by reason with their first lines, and repairs. */
    public static final class Tally {
        private long read;
        private long accepted;
        private long synonyms;
        private final Map<DhRowCheck.Rejection, Long> rejected = new EnumMap<>(DhRowCheck.Rejection.class);
        private final Map<DhRowCheck.Rejection, List<String>> examples = new EnumMap<>(DhRowCheck.Rejection.class);
        private final Map<CanonicalNameRepair.Rule, Long> repairs = new EnumMap<>(CanonicalNameRepair.Rule.class);

        public long read() {
            return read;
        }

        public long accepted() {
            return accepted;
        }

        public long synonyms() {
            return synonyms;
        }

        public long rejectedTotal() {
            return rejected.values().stream().mapToLong(Long::longValue).sum();
        }

        public long rejected(DhRowCheck.Rejection rejection) {
            return rejected.getOrDefault(rejection, 0L);
        }

        public List<String> examples(DhRowCheck.Rejection rejection) {
            return Collections.unmodifiableList(examples.getOrDefault(rejection, List.of()));
        }

        public long repairs(CanonicalNameRepair.Rule rule) {
            return repairs.getOrDefault(rule, 0L);
        }
    }

    /** The tables of {@value #DDL} in {@code next}, without their indexes, and the two staging tables. */
    public void createTables(Statement statement) throws SQLException {
        for (String ddl : statements()) {
            if (!isIndex(ddl)) {
                statement.execute(ddl);
            }
        }
        statement.execute("CREATE UNLOGGED TABLE " + schema + ".staging_taxon (seq BIGINT NOT NULL, taxon_id TEXT NOT NULL,"
                + " parent_taxon_id TEXT, scientific_name TEXT NOT NULL, canonical_name TEXT NOT NULL, authorship TEXT,"
                + " rank TEXT, page_id BIGINT, landmark SMALLINT, dataset_id TEXT NOT NULL, source TEXT NOT NULL,"
                + " further_information TEXT, match_key TEXT NOT NULL)");
        statement.execute("CREATE UNLOGGED TABLE " + schema + ".staging_synonym (synonym_id TEXT NOT NULL,"
                + " accepted_taxon_id TEXT NOT NULL, scientific_name TEXT NOT NULL, canonical_name TEXT NOT NULL,"
                + " authorship TEXT, rank TEXT, dataset_id TEXT NOT NULL, source TEXT NOT NULL,"
                + " further_information TEXT, match_key TEXT NOT NULL)");
    }

    /**
     * Streams every row after the header of {@code taxa} into the staging tables: accepted taxa and synonyms with their
     * repaired canonical name and its match key, each rejected row counted by reason ({@code eol.import.rejected},
     * tagged {@code reason}) and left out. An empty line is not a row.
     */
    public Tally copy(Connection connection, BufferedReader taxa, DhColumns columns) throws SQLException {
        MethodObserver methodObserver = observer.forMethod("copy");
        methodObserver.arguments(i -> i
                .notNull(connection, "connection")
                .notNull(taxa, "taxa")
                .notNull(columns, "columns"))
                .throwWhenInvalid();
        CopyManager copy = connection.unwrap(PGConnection.class).getCopyAPI();
        Tally tally = new Tally();
        StringBuilder taxonRows = new StringBuilder();
        StringBuilder synonymRows = new StringBuilder();
        int taxonBatch = 0;
        int synonymBatch = 0;
        try {
            for (String line = taxa.readLine(); line != null; line = taxa.readLine()) {
                if (line.isBlank()) {
                    continue;
                }
                tally.read++;
                DhRowCheck.Checked checked = DhRowCheck.check(columns.row(line));
                switch (checked) {
                    case DhRowCheck.Accepted accepted -> {
                        tally.accepted++;
                        appendTaxon(taxonRows, accepted, tally.accepted, tally);
                        taxonBatch++;
                    }
                    case DhRowCheck.Synonym synonym -> {
                        tally.synonyms++;
                        appendSynonym(synonymRows, synonym, tally);
                        synonymBatch++;
                    }
                    case DhRowCheck.Rejected rejected -> reject(methodObserver, tally, rejected.rejection(), line);
                }
                if (taxonBatch >= BATCH) {
                    flush(copy, "staging_taxon", taxonRows);
                    taxonBatch = 0;
                }
                if (synonymBatch >= BATCH) {
                    flush(copy, "staging_synonym", synonymRows);
                    synonymBatch = 0;
                }
                if (tally.read % PROGRESS_EVERY == 0) {
                    System.out.println("  read " + tally.read + " rows (" + tally.accepted + " accepted, "
                            + tally.synonyms + " synonyms, " + tally.rejectedTotal() + " rejected)");
                }
            }
            flush(copy, "staging_taxon", taxonRows);
            flush(copy, "staging_synonym", synonymRows);
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read the hierarchy file", e);
        }
        return tally;
    }

    private static void reject(MethodObserver methodObserver, Tally tally, DhRowCheck.Rejection rejection, String line) {
        methodObserver.refused(rejection.constraint()).observe(Level.WARN);
        Metric.counter("eol.import.rejected").tag("reason", rejection.name()).incrementCounter();
        tally.rejected.merge(rejection, 1L, Long::sum);
        List<String> examples = tally.examples.computeIfAbsent(rejection, r -> new ArrayList<>());
        if (examples.size() < EXAMPLES) {
            examples.add(line);
        }
    }

    private static void appendTaxon(StringBuilder rows, DhRowCheck.Accepted accepted, long seq, Tally tally) {
        DhRow row = accepted.row();
        String canonical = repaired(row, tally);
        appendRow(rows, String.valueOf(seq), NamedValues.value(accepted.name()), accepted.parent(), row.scientificName(),
                canonical, blankAsNull(row.authorship()), blankAsNull(row.taxonRank()),
                accepted.pageId() == null ? null : NamedValues.value(accepted.pageId()),
                accepted.landmark() == null ? null : String.valueOf(NamedValues.value(accepted.landmark())),
                row.datasetId(), row.source(), blankAsNull(row.furtherInformationUrl()),
                EolSearchName.of(canonical).matchKey());
    }

    private static void appendSynonym(StringBuilder rows, DhRowCheck.Synonym synonym, Tally tally) {
        DhRow row = synonym.row();
        String canonical = repaired(row, tally);
        appendRow(rows, NamedValues.value(synonym.name()), synonym.acceptedTaxon(), row.scientificName(), canonical,
                blankAsNull(row.authorship()), blankAsNull(row.taxonRank()), row.datasetId(), row.source(),
                blankAsNull(row.furtherInformationUrl()), EolSearchName.of(canonical).matchKey());
    }

    private static String repaired(DhRow row, Tally tally) {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair(row.scientificName(), row.canonicalName(),
                blankAsNull(row.authorship()));
        if (repaired.rule() != null) {
            tally.repairs.merge(repaired.rule(), 1L, Long::sum);
        }
        return repaired.canonicalName();
    }

    private static @Nullable String blankAsNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** One line of {@code COPY}'s text format: tab-separated, {@code \N} for null, backslash escapes. */
    private static void appendRow(StringBuilder rows, @Nullable String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                rows.append('\t');
            }
            String value = values[i];
            if (value == null) {
                rows.append("\\N");
                continue;
            }
            for (int c = 0; c < value.length(); c++) {
                char ch = value.charAt(c);
                switch (ch) {
                    case '\\' -> rows.append("\\\\");
                    case '\t' -> rows.append("\\t");
                    case '\n' -> rows.append("\\n");
                    case '\r' -> rows.append("\\r");
                    default -> rows.append(ch);
                }
            }
        }
        rows.append('\n');
    }

    private void flush(CopyManager copy, String table, StringBuilder rows) throws SQLException, IOException {
        if (rows.isEmpty()) {
            return;
        }
        String columns = "staging_taxon".equals(table)
                ? "seq, taxon_id, parent_taxon_id, scientific_name, canonical_name, authorship, rank, page_id, landmark,"
                + " dataset_id, source, further_information, match_key"
                : "synonym_id, accepted_taxon_id, scientific_name, canonical_name, authorship, rank, dataset_id, source,"
                + " further_information, match_key";
        copy.copyIn("COPY " + schema + "." + table + " (" + columns + ") FROM STDIN", new StringReader(rows.toString()));
        rows.setLength(0);
    }

    /**
     * Inserts the staged rows into {@code taxon} and {@code synonym}. A taxon keeps its staging sequence number as
     * its id, so the parent's id is found by joining the staging table to itself and every taxon goes in with one
     * statement; Postgres checks the parent foreign key at the end of it. A parent the file lacks leaves
     * {@code parent_id} null and a synonym whose accepted taxon is missing is not inserted: {@link StructureChecks}
     * reports both from the staging tables.
     */
    public void insertKeyed(Statement statement) throws SQLException {
        statement.execute("INSERT INTO " + schema + ".taxon (id, taxon_id, parent_id, scientific_name, canonical_name,"
                + " authorship, rank, page_id, landmark, dataset_id, source, further_information, match_key)"
                + " OVERRIDING SYSTEM VALUE"
                + " SELECT s.seq, s.taxon_id, p.seq, s.scientific_name, s.canonical_name, s.authorship, s.rank,"
                + " s.page_id, s.landmark, s.dataset_id, s.source, s.further_information, s.match_key"
                + " FROM " + schema + ".staging_taxon s LEFT JOIN " + schema + ".staging_taxon p"
                + " ON p.taxon_id = s.parent_taxon_id");
        statement.execute("SELECT setval(pg_get_serial_sequence('" + schema + ".taxon', 'id'), max(id))"
                + " FROM " + schema + ".taxon HAVING max(id) IS NOT NULL");
        statement.execute("INSERT INTO " + schema + ".synonym (synonym_id, accepted_id, scientific_name, canonical_name,"
                + " authorship, rank, dataset_id, source, further_information, match_key)"
                + " SELECT s.synonym_id, t.id, s.scientific_name, s.canonical_name, s.authorship, s.rank, s.dataset_id,"
                + " s.source, s.further_information, s.match_key"
                + " FROM " + schema + ".staging_synonym s JOIN " + schema + ".taxon t ON t.taxon_id = s.accepted_taxon_id");
    }

    /**
     * The indexes of {@value #DDL}: the plain ones ({@code unique} false) before the structure checks, which walk
     * {@code parent_id}, and the unique ones after the checks have found no duplicate page id.
     */
    public void createIndexes(Statement statement, Boolean unique) throws SQLException {
        observer.arguments("createIndexes", i -> i
                .notNull(unique, "unique"))
                .throwWhenInvalid();
        for (String ddl : statements()) {
            if (isIndex(ddl) && isUnique(ddl) == unique) {
                statement.execute(ddl);
            }
        }
        statement.execute("ANALYZE " + schema + ".taxon");
        statement.execute("ANALYZE " + schema + ".synonym");
    }

    public void dropStaging(Statement statement) throws SQLException {
        statement.execute("DROP TABLE " + schema + ".staging_taxon");
        statement.execute("DROP TABLE " + schema + ".staging_synonym");
    }

    /**
     * The statements of {@value #DDL} without their leading comments, and without its {@code DROP}s: {@code next} is
     * always a fresh schema. They name tables unqualified, so they run with {@code search_path} set to {@code next}.
     */
    private static List<String> statements() {
        MethodObserver methodObserver = observer.forMethod("statements");
        String sql;
        try (InputStream in = StagingLoad.class.getClassLoader().getResourceAsStream(DDL)) {
            methodObserver.state(s -> s.notNull(in, "ddlOnClasspath")).throwWhenInvalid();
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("resourceRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + DDL, e);
        }
        return Arrays.stream(sql.split(";"))
                .map(StagingLoad::withoutLeadingComments)
                .filter(ddl -> !ddl.isEmpty())
                .filter(ddl -> !ddl.toUpperCase(Locale.ROOT).startsWith("DROP "))
                .toList();
    }

    private static boolean isIndex(String ddl) {
        String upper = ddl.toUpperCase(Locale.ROOT);
        return upper.startsWith("CREATE INDEX ") || upper.startsWith("CREATE UNIQUE INDEX ");
    }

    private static boolean isUnique(String ddl) {
        return ddl.toUpperCase(Locale.ROOT).startsWith("CREATE UNIQUE INDEX ");
    }

    private static String withoutLeadingComments(String statement) {
        String remaining = statement.strip();
        while (remaining.startsWith("--")) {
            int lineEnd = remaining.indexOf('\n');
            remaining = lineEnd < 0 ? "" : remaining.substring(lineEnd + 1).strip();
        }
        return remaining;
    }
}
