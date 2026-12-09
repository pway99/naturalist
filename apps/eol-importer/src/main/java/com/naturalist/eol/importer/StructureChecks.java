package com.naturalist.eol.importer;

import com.naturalist.observability.Observer;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * The checks a loaded release must pass before it can be promoted, run over the {@code next} schema after the keyed
 * insert: one root; every parent and every synonym's accepted taxon in the file; every lineage reaching the root within
 * {@value #MAX_DEPTH} steps, so no parent cycle (J4, Pat 2026-12-08); page ids unique. Each failure names its check,
 * how many rows break it, and the first few.
 */
public final class StructureChecks {

    /** The lineage guard the read side uses too: a lineage longer than this is a cycle. */
    static final int MAX_DEPTH = 200;
    private static final int EXAMPLES = 5;
    private static final String REACHED = "eol_import_reached";

    private static final Observer observer = Observer.forClass(StructureChecks.class);

    private final String schema;

    public StructureChecks(ImportSchemas schemas) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas"))
                .throwWhenInvalid();
        this.schema = schemas.next();
    }

    /** One check; {@link #constraint()} is the rule as the importer's refusal names it. */
    public enum Check {
        SINGLE_ROOT("singleRoot"),
        PARENTS_EXIST("parentsExist"),
        ACCEPTED_TAXA_EXIST("acceptedTaxaExist"),
        LINEAGES_REACH_ROOT("lineagesReachRoot"),
        PAGE_IDS_UNIQUE("pageIdsUnique");

        private final String constraint;

        Check(String constraint) {
            this.constraint = constraint;
        }

        public String constraint() {
            return constraint;
        }
    }

    /** A check that failed: how many rows break it, and the first of them. */
    public record Failure(Check check, Long count, List<String> examples) {

        public String describe() {
            return check.name() + ": " + count + (examples.isEmpty() ? "" : " (first: " + String.join(", ", examples) + ")");
        }
    }

    /** Every failure, in {@link Check} order; empty when the release is sound. */
    public List<Failure> check(Statement statement) throws SQLException {
        observer.arguments("check", i -> i
                .notNull(statement, "statement"))
                .throwWhenInvalid();
        List<Failure> failures = new ArrayList<>();
        long roots = count(statement, "SELECT count(*) FROM " + schema + ".staging_taxon WHERE parent_taxon_id IS NULL");
        if (roots != 1) {
            failures.add(new Failure(Check.SINGLE_ROOT, roots, examples(statement, "SELECT count(*) OVER (), taxon_id FROM "
                    + schema + ".staging_taxon WHERE parent_taxon_id IS NULL ORDER BY taxon_id")));
        }
        addIfAny(failures, statement, Check.PARENTS_EXIST, "SELECT count(*) OVER (), s.taxon_id || ' -> ' || s.parent_taxon_id"
                + " FROM " + schema + ".staging_taxon s WHERE s.parent_taxon_id IS NOT NULL AND NOT EXISTS"
                + " (SELECT 1 FROM " + schema + ".staging_taxon p WHERE p.taxon_id = s.parent_taxon_id) ORDER BY s.taxon_id");
        addIfAny(failures, statement, Check.ACCEPTED_TAXA_EXIST, "SELECT count(*) OVER (), s.synonym_id || ' -> '"
                + " || s.accepted_taxon_id FROM " + schema + ".staging_synonym s WHERE NOT EXISTS"
                + " (SELECT 1 FROM " + schema + ".staging_taxon t WHERE t.taxon_id = s.accepted_taxon_id) ORDER BY s.synonym_id");
        lineagesReachRoot(failures, statement);
        addIfAny(failures, statement, Check.PAGE_IDS_UNIQUE, "SELECT count(*) OVER (), page_id::text FROM " + schema
                + ".staging_taxon WHERE page_id IS NOT NULL GROUP BY page_id HAVING count(*) > 1 ORDER BY page_id");
        return failures;
    }

    /**
     * The taxa the root reaches go into a temporary table, which is analyzed before the anti-join. Planned against
     * the recursive query itself, Postgres estimated a few dozen rows, and the anti-join over it did not finish in
     * over an hour on DH 3.2's 2.5 million taxa. The table is the session's own and is dropped here; if the anti-join
     * throws, the caller's transaction rolls the table back with everything else.
     */
    private void lineagesReachRoot(List<Failure> failures, Statement statement) throws SQLException {
        // Left over only if a caller ran the checks on a reused autocommit session.
        statement.execute("DROP TABLE IF EXISTS pg_temp." + REACHED);
        statement.execute("CREATE TEMPORARY TABLE " + REACHED + " AS WITH RECURSIVE down (id, depth) AS ("
                + " SELECT id, 1 FROM " + schema + ".taxon WHERE parent_id IS NULL"
                + " UNION ALL SELECT t.id, d.depth + 1 FROM " + schema + ".taxon t JOIN down d ON t.parent_id = d.id"
                + " WHERE d.depth < " + MAX_DEPTH + ")"
                + " SELECT id FROM down");
        statement.execute("ANALYZE pg_temp." + REACHED);
        addIfAny(failures, statement, Check.LINEAGES_REACH_ROOT, "SELECT count(*) OVER (), t.taxon_id FROM " + schema
                + ".taxon t WHERE NOT EXISTS (SELECT 1 FROM pg_temp." + REACHED + " r WHERE r.id = t.id)"
                + " ORDER BY t.taxon_id");
        statement.execute("DROP TABLE pg_temp." + REACHED);
    }

    private static void addIfAny(List<Failure> failures, Statement statement, Check check, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql + " LIMIT " + EXAMPLES)) {
            long count = 0;
            List<String> examples = new ArrayList<>();
            while (rows.next()) {
                count = rows.getLong(1);
                examples.add(rows.getString(2));
            }
            if (count > 0) {
                failures.add(new Failure(check, count, examples));
            }
        }
    }

    private static List<String> examples(Statement statement, String sql) throws SQLException {
        List<String> examples = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(sql + " LIMIT " + EXAMPLES)) {
            while (rows.next()) {
                examples.add(rows.getString(2));
            }
        }
        return examples;
    }

    private static long count(Statement statement, String sql) throws SQLException {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
