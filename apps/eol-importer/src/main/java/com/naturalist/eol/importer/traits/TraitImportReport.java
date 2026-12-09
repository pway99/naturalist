package com.naturalist.eol.importer.traits;

import com.naturalist.eol.importer.ImportSchemas;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes {@code <report-dir>/traits-<snapshot>-report.md} for a traits load: the export's {@code source.txt}; rows
 * read per file; records by value kind, by predicate (the first {@value #TOP_PREDICATES}) and by resource, exported
 * against imported whole; pages not in the live Dynamic Hierarchy; resources by licence and origin, every
 * {@code unknown} one listed; placeholder resources and label-less terms added; values changed or entries skipped
 * with their row kept (unknown term kinds, bad positions, resource-list entries without an id); rejections by reason
 * and file with
 * their first rows; the structure checks; and the difference from the live release. It is written before the
 * structure checks decide, so a refused load still leaves its report.
 */
public final class TraitImportReport {

    static final String HIERARCHY = "eol_hierarchy";
    private static final int TOP_PREDICATES = 50;
    private static final int EXAMPLES = 5;
    private static final Observer observer = Observer.forClass(TraitImportReport.class);

    private final ImportSchemas schemas;
    private final Path reportDir;

    public TraitImportReport(ImportSchemas schemas, Path reportDir) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas")
                .notNull(reportDir, "reportDir"))
                .throwWhenInvalid();
        this.schemas = schemas;
        this.reportDir = reportDir;
    }

    /** The release a report describes, as the {@code traits load} command was given it. */
    public record Release(String name, String snapshot, String zenodoRecord, String md5, String archive,
                          String directory, @Nullable String licence) {
    }

    public Path write(Statement statement, Release release, Map<String, String> source, TraitRejections tally,
                      List<TraitStructureChecks.Failure> failures) throws SQLException {
        MethodObserver methodObserver = observer.forMethod("write");
        methodObserver.arguments(i -> i
                .notNull(statement, "statement")
                .notNull(release, "release")
                .notNull(source, "source")
                .notNull(tally, "tally")
                .notNull(failures, "failures"))
                .throwWhenInvalid();
        String next = schemas.next();
        StringBuilder md = new StringBuilder();
        md.append("# EOL TraitBank ").append(release.snapshot()).append(": import report\n\n");
        md.append("Release `").append(release.name()).append("`, Zenodo record ").append(release.zenodoRecord())
                .append(", archive `").append(release.archive()).append("`, md5 `").append(release.md5())
                .append("`, release licence ").append(release.licence() == null ? "not given" : release.licence())
                .append(". CSV set `").append(release.directory()).append("`. Loaded into `").append(next)
                .append("`.\n\n");

        md.append("## The export (source.txt)\n\n| Key | Value |\n|---|---|\n");
        source.forEach((key, value) -> md.append("| ").append(cell(key)).append(" | ").append(cell(value)).append(" |\n"));

        md.append("\n## Rows\n\n| File | Read | Rejected |\n|---|---|---|\n");
        for (TraitCsvSet.File file : TraitCsvSet.File.values()) {
            long rejected = 0;
            for (TraitRejections.Reason reason : TraitRejections.Reason.values()) {
                rejected += tally.rejected(reason, file);
            }
            md.append("| ").append(file.fileName()).append(" | ").append(tally.read(file)).append(" | ")
                    .append(rejected).append(" |\n");
        }
        md.append("\n| Table | Rows |\n|---|---|\n");
        for (String table : List.of("trait", "trait_person", "metadata", "trait_metadata", "inferred", "term",
                "term_parent", "resource", "source", "citation", "remark", "method", "subject_name", "literal")) {
            md.append("| ").append(table).append(" | ").append(count(statement, "SELECT count(*) FROM " + next + "."
                    + table)).append(" |\n");
        }

        md.append("\n## Records by value kind\n\n| Kind | Records |\n|---|---|\n");
        try (ResultSet rows = statement.executeQuery("SELECT value_kind, count(*) FROM " + next + ".trait GROUP BY 1"
                     + " ORDER BY 2 DESC, 1")) {
            while (rows.next()) {
                md.append("| ").append(kind(rows.getString(1))).append(" | ").append(rows.getLong(2)).append(" |\n");
            }
        }

        md.append("\n## Records by predicate (first ").append(TOP_PREDICATES)
                .append(")\n\n| Predicate | Label | Records |\n|---|---|---|\n");
        try (ResultSet rows = statement.executeQuery("SELECT p.uri, p.label, count(*) FROM " + next + ".trait t JOIN "
                     + next + ".term p ON p.id = t.predicate_id GROUP BY p.uri, p.label ORDER BY 3 DESC, 1 LIMIT "
                     + TOP_PREDICATES)) {
            while (rows.next()) {
                md.append("| ").append(cell(rows.getString(1))).append(" | ").append(cell(rows.getString(2)))
                        .append(" | ").append(rows.getLong(3)).append(" |\n");
            }
        }

        appendResources(md, statement, tally);
        appendLicences(md, statement);

        md.append("\n## Pages not in the live Dynamic Hierarchy\n\n");
        if (count(statement, "SELECT count(*) FROM pg_tables WHERE schemaname = '" + HIERARCHY
                + "' AND tablename = 'taxon'") == 0) {
            md.append("No `").append(HIERARCHY).append("` to compare with.\n");
        } else {
            List<String> pages = new ArrayList<>();
            long missing = 0;
            try (ResultSet rows = statement.executeQuery("SELECT count(*) OVER (), page_id FROM (SELECT DISTINCT"
                         + " t.page_id FROM " + next + ".trait t WHERE NOT EXISTS (SELECT 1 FROM " + HIERARCHY
                         + ".taxon h WHERE h.page_id = t.page_id)) p ORDER BY page_id LIMIT " + EXAMPLES)) {
                while (rows.next()) {
                    missing = rows.getLong(1);
                    pages.add(rows.getString(2));
                }
            }
            md.append("Pages with records: ").append(count(statement, "SELECT count(DISTINCT page_id) FROM " + next
                    + ".trait")).append("; not in `").append(HIERARCHY).append("`: ").append(missing)
                    .append(pages.isEmpty() ? "" : " (first: " + String.join(", ", pages) + ")").append(".\n");
        }

        md.append("\n## Added by the load\n\n| Addition | Count | First |\n|---|---|---|\n");
        for (TraitRejections.Addition addition : TraitRejections.Addition.values()) {
            md.append("| ").append(addition.constraint()).append(" | ").append(tally.added(addition)).append(" | ")
                    .append(examples(tally.examples(addition))).append(" |\n");
        }

        md.append("\n## Changed or skipped, row kept\n\n| Change | Count | First |\n|---|---|---|\n");
        for (TraitRejections.Change change : TraitRejections.Change.values()) {
            md.append("| ").append(change.constraint()).append(" | ").append(tally.changed(change)).append(" | ")
                    .append(examples(tally.examples(change))).append(" |\n");
        }

        md.append("\n## Rejected rows\n\n| Rejection | Rows | By file | First rows |\n|---|---|---|---|\n");
        for (TraitRejections.Reason reason : TraitRejections.Reason.values()) {
            List<String> files = new ArrayList<>();
            for (TraitCsvSet.File file : TraitCsvSet.File.values()) {
                long count = tally.rejected(reason, file);
                if (count > 0) {
                    files.add(file.fileName() + " " + count);
                }
            }
            md.append("| ").append(reason.constraint()).append(" | ").append(tally.rejected(reason)).append(" | ")
                    .append(String.join(", ", files)).append(" | ").append(examples(tally.examples(reason)))
                    .append(" |\n");
        }
        md.append("\nOn the June 2026 dump expect about 19.64M records imported and 3.87M rejected, mostly no-page,"
                + " no-resource and no-predicate from half-loaded sources, unreadable no more than ~16k. A count far"
                + " from those means the export is wrong: look before promoting.\n");

        md.append("\n## Structure checks\n\n");
        if (failures.isEmpty()) {
            md.append("All passed: record and metadata keys unique, every staged record and linked metadata row"
                    + " inserted.\n");
        } else {
            md.append("**Failed; nothing can be promoted.**\n\n");
            for (TraitStructureChecks.Failure failure : failures) {
                md.append("- ").append(cell(failure.describe())).append("\n");
            }
        }

        md.append("\n## Against the live release\n\n");
        appendDiff(md, statement);

        Path report = reportDir.resolve("traits-" + release.snapshot() + "-report.md");
        try {
            Files.createDirectories(reportDir);
            Files.writeString(report, md.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("fileWrite", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot write the import report " + report, e);
        }
        return report;
    }

    private void appendResources(StringBuilder md, Statement statement, TraitRejections tally) throws SQLException {
        Map<String, String> titles = new HashMap<>();
        try (ResultSet rows = statement.executeQuery("SELECT id, title FROM " + schemas.next() + ".resource")) {
            while (rows.next()) {
                titles.put(rows.getString(1), rows.getString(2));
            }
        }
        md.append("\n## Records by resource\n\nExported (every record of the resource in traits.csv) against imported"
                + " whole.\n\n| Resource | Title | Exported | Whole | Rejected |\n|---|---|---|---|---|\n");
        for (Map.Entry<String, TraitRejections.ResourceTally> entry : tally.byResource().entrySet()) {
            TraitRejections.ResourceTally resource = entry.getValue();
            List<String> reasons = new ArrayList<>();
            resource.rejected().forEach((reason, count) -> reasons.add(reason.constraint() + " " + count));
            md.append("| ").append(cell(entry.getKey())).append(" | ").append(cell(titles.get(entry.getKey())))
                    .append(" | ").append(resource.exported()).append(" | ").append(resource.whole()).append(" | ")
                    .append(String.join(", ", reasons)).append(" |\n");
        }
    }

    private void appendLicences(StringBuilder md, Statement statement) throws SQLException {
        String next = schemas.next();
        md.append("\n## Resources by licence\n\n| Licence | Origin | Resources | Records |\n|---|---|---|---|\n");
        try (ResultSet rows = statement.executeQuery("SELECT r.licence, r.licence_origin, count(*),"
                     + " coalesce(sum(n.records), 0) FROM " + next + ".resource r LEFT JOIN (SELECT resource_id,"
                     + " count(*) AS records FROM " + next + ".trait GROUP BY resource_id) n ON n.resource_id = r.id"
                     + " GROUP BY 1, 2 ORDER BY 4 DESC, 1, 2")) {
            while (rows.next()) {
                md.append("| ").append(cell(rows.getString(1))).append(" | ").append(rows.getString(2)).append(" | ")
                        .append(rows.getLong(3)).append(" | ").append(rows.getLong(4)).append(" |\n");
            }
        }
        md.append("\nResources whose licence is `unknown` (\"licence not stated by EOL\" until the licences file"
                + " settles it):\n\n| Resource | Title | Partner | Records |\n|---|---|---|---|\n");
        try (ResultSet rows = statement.executeQuery("SELECT r.id, r.title, r.partner, coalesce(n.records, 0) FROM "
                     + next + ".resource r LEFT JOIN (SELECT resource_id, count(*) AS records FROM " + next
                     + ".trait GROUP BY resource_id) n ON n.resource_id = r.id WHERE r.licence = 'unknown'"
                     + " ORDER BY 4 DESC, 1")) {
            while (rows.next()) {
                md.append("| ").append(rows.getInt(1)).append(" | ").append(cell(rows.getString(2))).append(" | ")
                        .append(cell(rows.getString(3))).append(" | ").append(rows.getLong(4)).append(" |\n");
            }
        }
    }

    private void appendDiff(StringBuilder md, Statement statement) throws SQLException {
        String live = schemas.live();
        String next = schemas.next();
        if (count(statement, "SELECT count(*) FROM pg_tables WHERE schemaname = '" + live
                + "' AND tablename = 'trait'") == 0) {
            md.append("No live release in `").append(live).append("` to compare with.\n");
            return;
        }
        md.append("Compared with `").append(live).append("`.\n\n| Change | Rows | First |\n|---|---|---|\n");
        diffRow(md, statement, "records added", "SELECT count(*) OVER (), n.trait_pk FROM " + next + ".trait n WHERE"
                + " NOT EXISTS (SELECT 1 FROM " + live + ".trait l WHERE l.trait_pk = n.trait_pk) ORDER BY n.trait_pk");
        diffRow(md, statement, "records removed", "SELECT count(*) OVER (), l.trait_pk FROM " + live + ".trait l WHERE"
                + " NOT EXISTS (SELECT 1 FROM " + next + ".trait n WHERE n.trait_pk = l.trait_pk) ORDER BY l.trait_pk");
        diffRow(md, statement, "records changed", "SELECT count(*) OVER (), n.trait_pk FROM " + live + ".trait l JOIN "
                + next + ".trait n ON n.trait_pk = l.trait_pk"
                + " JOIN " + live + ".term lp ON lp.id = l.predicate_id JOIN " + next + ".term np ON np.id = n.predicate_id"
                + " LEFT JOIN " + live + ".term lv ON lv.id = l.value_term_id LEFT JOIN " + next
                + ".term nv ON nv.id = n.value_term_id"
                + " LEFT JOIN " + live + ".literal ll ON ll.id = l.literal_id LEFT JOIN " + next
                + ".literal nl ON nl.id = n.literal_id"
                + " WHERE (l.page_id, l.resource_id, lp.uri, l.value_kind, lv.uri, l.object_page_id, ll.text,"
                + " l.measurement, l.normal_measurement) IS DISTINCT FROM (n.page_id, n.resource_id, np.uri,"
                + " n.value_kind, nv.uri, n.object_page_id, nl.text, n.measurement, n.normal_measurement)"
                + " ORDER BY n.trait_pk");
        diffRow(md, statement, "resources added", "SELECT count(*) OVER (), n.id || ' ' || n.title FROM " + next
                + ".resource n WHERE NOT EXISTS (SELECT 1 FROM " + live + ".resource l WHERE l.id = n.id) ORDER BY n.id");
        diffRow(md, statement, "resources removed", "SELECT count(*) OVER (), l.id || ' ' || l.title FROM " + live
                + ".resource l WHERE NOT EXISTS (SELECT 1 FROM " + next + ".resource n WHERE n.id = l.id) ORDER BY l.id");
    }

    private static void diffRow(StringBuilder md, Statement statement, String change, String sql) throws SQLException {
        long count = 0;
        List<String> examples = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(sql + " LIMIT " + EXAMPLES)) {
            while (rows.next()) {
                count = rows.getLong(1);
                examples.add(rows.getString(2));
            }
        }
        md.append("| ").append(change).append(" | ").append(count).append(" | ").append(examples(examples))
                .append(" |\n");
    }

    private static String kind(String letter) {
        return switch (letter) {
            case "T" -> "term";
            case "M" -> "measurement";
            case "L" -> "text";
            case "P" -> "page";
            default -> letter;
        };
    }

    private static String examples(List<String> examples) {
        List<String> cells = new ArrayList<>();
        for (String example : examples) {
            cells.add("`" + cell(example) + "`");
        }
        return String.join("<br>", cells);
    }

    private static String cell(@Nullable String text) {
        return text == null ? "" : text.replace("|", "\\|").replace("`", "'").replace("\r", " ").replace("\n", " ")
                .replace("\t", " ");
    }

    private static long count(Statement statement, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
