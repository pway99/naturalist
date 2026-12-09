package com.naturalist.eol.importer.traits;

import com.naturalist.eol.importer.ImportSchemas;
import com.naturalist.observability.Observer;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * The checks a loaded TraitBank release must pass before it can be promoted. {@link #beforeInsert} runs over the
 * staging tables: record keys unique, metadata keys unique (a duplicate would otherwise break the keyed insert).
 * {@link #afterInsert} runs over the release's tables: every staged record and every linked metadata row was
 * inserted, so no join lost a term, resource or text. Terms and resources a record lacks are added before the insert
 * (label-less terms, placeholder resources) and links to records that were not imported are rejected, so the foreign
 * keys {@link TraitStagingLoad#finish} restores hold by construction and are validated there once more.
 */
public final class TraitStructureChecks {

    private static final int EXAMPLES = 5;
    private static final Observer observer = Observer.forClass(TraitStructureChecks.class);

    private final String schema;

    public TraitStructureChecks(ImportSchemas schemas) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas"))
                .throwWhenInvalid();
        this.schema = schemas.next();
    }

    /** One check; {@link #constraint()} is the rule as the importer's refusal names it. */
    public enum Check {
        TRAIT_PKS_UNIQUE("traitPksUnique"),
        METADATA_PKS_UNIQUE("metadataPksUnique"),
        TRAITS_ALL_INSERTED("traitsAllInserted"),
        METADATA_ALL_INSERTED("metadataAllInserted");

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

    public List<Failure> beforeInsert(Statement statement) throws SQLException {
        observer.arguments("beforeInsert", i -> i
                .notNull(statement, "statement"))
                .throwWhenInvalid();
        List<Failure> failures = new ArrayList<>();
        addIfAny(failures, statement, Check.TRAIT_PKS_UNIQUE, "SELECT count(*) OVER (), trait_pk FROM " + schema
                + ".staging_trait GROUP BY trait_pk HAVING count(*) > 1 ORDER BY trait_pk");
        addIfAny(failures, statement, Check.METADATA_PKS_UNIQUE, "SELECT count(*) OVER (), metadata_pk FROM " + schema
                + ".staging_metadata GROUP BY metadata_pk HAVING count(*) > 1 ORDER BY metadata_pk");
        return failures;
    }

    public List<Failure> afterInsert(Statement statement) throws SQLException {
        observer.arguments("afterInsert", i -> i
                .notNull(statement, "statement"))
                .throwWhenInvalid();
        List<Failure> failures = new ArrayList<>();
        addIfAny(failures, statement, Check.TRAITS_ALL_INSERTED, "SELECT count(*) OVER (), s.trait_pk FROM " + schema
                + ".staging_trait s WHERE NOT EXISTS (SELECT 1 FROM " + schema + ".trait t WHERE t.trait_pk = s.trait_pk)"
                + " ORDER BY s.trait_pk");
        addIfAny(failures, statement, Check.METADATA_ALL_INSERTED, "SELECT count(*) OVER (), s.metadata_pk FROM "
                + schema + ".staging_metadata s JOIN " + schema + ".staging_linked_metadata k"
                + " ON k.metadata_pk = s.metadata_pk WHERE NOT EXISTS (SELECT 1 FROM " + schema
                + ".metadata m WHERE m.metadata_pk = s.metadata_pk) ORDER BY s.metadata_pk");
        return failures;
    }

    private static void addIfAny(List<Failure> failures, Statement statement, Check check, String sql)
            throws SQLException {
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
}
