package com.naturalist.eol.importer;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes {@code <report-dir>/<version>-report.md} for a load: rows by status and by rank, both canonical-name repairs,
 * accepted taxa without a page id, the rejected rows by reason with the first {@value #EXAMPLES} of each, the structure
 * checks, and the difference from the live release when there is one (page ids lost, changed and new; taxa
 * re-parented, by parent page id; canonical names changed on the same page id). It is written before the structure
 * checks decide, so a refused load still leaves its report.
 */
public final class ImportReport {

    private static final int EXAMPLES = 5;
    private static final Observer observer = Observer.forClass(ImportReport.class);

    private final ImportSchemas schemas;
    private final Path reportDir;

    public ImportReport(ImportSchemas schemas, Path reportDir) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas")
                .notNull(reportDir, "reportDir"))
                .throwWhenInvalid();
        this.schemas = schemas;
        this.reportDir = reportDir;
    }

    /** The release a report describes, as the {@code load} command was given it. */
    public record Release(String version, String zenodoRecord, String md5, String archive) {
    }

    /** Where the report for {@code version} goes. */
    private Path pathFor(String version) {
        return reportDir.resolve(version + "-report.md");
    }

    public Path write(Statement statement, Release release, StagingLoad.Tally tally,
                      List<StructureChecks.Failure> failures) throws SQLException {
        MethodObserver methodObserver = observer.forMethod("write");
        methodObserver.arguments(i -> i
                .notNull(statement, "statement")
                .notNull(release, "release")
                .notNull(tally, "tally")
                .notNull(failures, "failures"))
                .throwWhenInvalid();
        String next = schemas.next();
        StringBuilder md = new StringBuilder();
        md.append("# EOL Dynamic Hierarchy ").append(release.version()).append(": import report\n\n");
        md.append("Archive `").append(release.archive()).append("`, md5 `").append(release.md5())
                .append("`, Zenodo record ").append(release.zenodoRecord()).append(". Loaded into `").append(next)
                .append("`.\n\n");

        md.append("## Rows\n\n| Status | Rows |\n|---|---|\n");
        md.append("| accepted | ").append(tally.accepted()).append(" |\n");
        md.append("| synonym | ").append(tally.synonyms()).append(" |\n");
        md.append("| rejected | ").append(tally.rejectedTotal()).append(" |\n");
        md.append("| read | ").append(tally.read()).append(" |\n\n");
        md.append("Accepted taxa without a page id: ")
                .append(count(statement, "SELECT count(*) FROM " + next + ".taxon WHERE page_id IS NULL")).append("\n\n");

        md.append("## canonicalName repairs\n\n| Rule | Rows |\n|---|---|\n");
        for (CanonicalNameRepair.Rule rule : CanonicalNameRepair.Rule.values()) {
            md.append("| ").append(rule.name()).append(" | ").append(tally.repairs(rule)).append(" |\n");
        }
        md.append("\nOn DH 3.2, HYBRID_SIGN fires on 3,820 rows and PARENTHESISED_AUTHOR on 11. A count far from those on"
                + " 3.2 means a rule is wrong: look before promoting.\n\n");

        md.append("## By rank\n\n| Rank | Accepted | Synonyms |\n|---|---|---|\n");
        try (ResultSet rows = statement.executeQuery("SELECT coalesce(rank, '(unranked)'), sum(a), sum(s) FROM ("
                     + " SELECT rank, 1 AS a, 0 AS s FROM " + next + ".taxon UNION ALL SELECT rank, 0, 1 FROM " + next
                     + ".synonym) x GROUP BY 1 ORDER BY 2 DESC, 3 DESC, 1")) {
            while (rows.next()) {
                md.append("| ").append(cell(rows.getString(1))).append(" | ").append(rows.getLong(2)).append(" | ")
                        .append(rows.getLong(3)).append(" |\n");
            }
        }

        md.append("\n## Rejected rows\n\n| Rejection | Rows | First rows |\n|---|---|---|\n");
        for (DhRowCheck.Rejection rejection : DhRowCheck.Rejection.values()) {
            List<String> examples = new ArrayList<>();
            for (String line : tally.examples(rejection)) {
                examples.add("`" + cell(line.replace("\t", " ⇥ ")) + "`");
            }
            md.append("| ").append(rejection.name()).append(" | ").append(tally.rejected(rejection)).append(" | ")
                    .append(String.join("<br>", examples)).append(" |\n");
        }

        md.append("\n## Structure checks\n\n");
        if (failures.isEmpty()) {
            md.append("All passed: one root, every parent and accepted taxon present, every lineage reaches the root"
                    + " within ").append(StructureChecks.MAX_DEPTH).append(" steps, page ids unique.\n");
        } else {
            md.append("**Failed; nothing can be promoted.**\n\n");
            for (StructureChecks.Failure failure : failures) {
                md.append("- ").append(cell(failure.describe())).append("\n");
            }
        }

        md.append("\n## Against the live release\n\n");
        appendDiff(md, statement);

        Path report = pathFor(release.version());
        try {
            Files.createDirectories(reportDir);
            Files.writeString(report, md.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("fileWrite", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot write the import report " + report, e);
        }
        return report;
    }

    private void appendDiff(StringBuilder md, Statement statement) throws SQLException {
        String live = schemas.live();
        String next = schemas.next();
        if (count(statement, "SELECT count(*) FROM pg_tables WHERE schemaname = '" + live + "' AND tablename = 'taxon'") == 0) {
            md.append("No live release in `").append(live).append("` to compare with.\n");
            return;
        }
        md.append("Compared with `").append(live).append("`.\n\n| Change | Rows | First |\n|---|---|---|\n");
        diffRow(md, statement, "page ids lost", "SELECT count(*) OVER (), l.page_id || ' ' || l.canonical_name FROM "
                + live + ".taxon l WHERE l.page_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + next
                + ".taxon n WHERE n.page_id = l.page_id) ORDER BY l.page_id");
        diffRow(md, statement, "page ids changed", "SELECT count(*) OVER (), n.taxon_id || ': ' || coalesce(l.page_id::text, '-')"
                + " || ' -> ' || coalesce(n.page_id::text, '-') FROM " + live + ".taxon l JOIN " + next
                + ".taxon n ON n.taxon_id = l.taxon_id WHERE l.page_id IS DISTINCT FROM n.page_id ORDER BY n.taxon_id");
        diffRow(md, statement, "page ids new", "SELECT count(*) OVER (), n.page_id || ' ' || n.canonical_name FROM "
                + next + ".taxon n WHERE n.page_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + live
                + ".taxon l WHERE l.page_id = n.page_id) ORDER BY n.page_id");
        diffRow(md, statement, "taxa re-parented", "SELECT count(*) OVER (), n.page_id || ' ' || n.canonical_name || ': '"
                + " || coalesce(lp.page_id::text, '-') || ' -> ' || coalesce(np.page_id::text, '-') FROM " + live
                + ".taxon l JOIN " + next + ".taxon n ON n.page_id = l.page_id LEFT JOIN " + live
                + ".taxon lp ON lp.id = l.parent_id LEFT JOIN " + next + ".taxon np ON np.id = n.parent_id"
                + " WHERE lp.page_id IS DISTINCT FROM np.page_id ORDER BY n.page_id");
        diffRow(md, statement, "canonical names changed", "SELECT count(*) OVER (), n.page_id || ': ' || l.canonical_name"
                + " || ' -> ' || n.canonical_name FROM " + live + ".taxon l JOIN " + next
                + ".taxon n ON n.page_id = l.page_id WHERE l.canonical_name <> n.canonical_name ORDER BY n.page_id");
    }

    private static void diffRow(StringBuilder md, Statement statement, String change, String sql) throws SQLException {
        long count = 0;
        List<String> examples = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(sql + " LIMIT " + EXAMPLES)) {
            while (rows.next()) {
                count = rows.getLong(1);
                examples.add(cell(rows.getString(2)));
            }
        }
        md.append("| ").append(change).append(" | ").append(count).append(" | ").append(String.join("<br>", examples))
                .append(" |\n");
    }

    private static String cell(String text) {
        return text == null ? "" : text.replace("|", "\\|").replace("`", "'").replace("\n", " ");
    }

    private static long count(Statement statement, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
