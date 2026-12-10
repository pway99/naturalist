package com.naturalist.eol.importer.traits;

import com.naturalist.authority.eol.traits.EolResourceName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.eol.importer.DdlStatements;
import com.naturalist.eol.importer.ImportSchemas;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds a TraitBank release's tables in the {@code next} schema, in three steps that run inside the caller's
 * transaction and commit nothing:
 *
 * <ol>
 *   <li>{@link #createTables}: the tables of {@value #DDL} without their index, and with their foreign keys held back
 *   until the rows are in (one validating join per key, instead of a check per row of twenty million), and the
 *   {@code UNLOGGED} staging tables.</li>
 *   <li>{@link #stage}: every file streamed row by row, checked, and sent with {@code COPY} into staging (text and
 *   URIs, never a database id); the resources, a thousand rows, go straight into {@code resource}. A row that fails
 *   a check is counted in {@link TraitRejections} and left out. Nothing is held but the current batch.</li>
 *   <li>{@link #insertKeyed}: placeholder resources and label-less terms for what the records use and the CSV set
 *   lacks, then each text table de-duplicated (by {@code md5(text)}, then the exact text), then the keyed inserts,
 *   which resolve every term, text, record and metadata id by join. Links whose record was not imported are counted
 *   and left out; so is metadata no imported record points to.</li>
 * </ol>
 * {@link #finish} then restores the foreign keys and the index and drops the staging tables.
 */
public final class TraitStagingLoad {

    static final String DDL = "schema/eol-traits.sql";

    /** EOL's record key, as {@code EolTraitName.fromTraitPk} accepts it. */
    private static final Pattern TRAIT_PK = Pattern.compile("^R[0-9]+-PK[0-9]+$|^[0-9a-f]{32}$");
    /** A metadata key, as {@code EolMetadataName.fromMetadataPk} accepts it. */
    private static final Pattern METADATA_PK = Pattern.compile("^[A-Za-z]+-[0-9]+$");
    private static final int MAX_METADATA_PK = 40;
    private static final Pattern MARKUP = Pattern.compile("<[^>]+>");
    /** A fraction as EOL writes a normalised measurement: a signed decimal over an unsigned one. */
    private static final Pattern FRACTION = Pattern.compile("\\s*([-+]?\\d+(?:\\.\\d+)?)\\s*/\\s*(\\d+(?:\\.\\d+)?)\\s*");
    private static final Set<String> TERM_KINDS = Set.of("MEASUREMENT", "ASSOCIATION", "VALUE", "METADATA");
    private static final Map<String, String> ROLES = Map.of("compiler", "C", "contributor", "N", "determined_by", "D");
    private static final String TERM_SLUG = "'t-' || substr(encode(sha256(convert_to(%s, 'UTF8')), 'hex'), 1, 20)";
    private static final String EOL_RESOURCE_PAGE = "https://eol.org/resources/";
    private static final int FETCH = 10_000;
    private static final long PROGRESS_EVERY = 1_000_000;

    /** The text tables, each with the staging column(s) its texts come from. */
    private static final List<String> TEXT_TABLES = List.of("source", "citation", "remark", "method", "subject_name",
            "literal");
    /** The staging tables {@link #stage} fills by {@code COPY}. */
    private static final List<String> COPIED_TABLES = List.of("staging_term", "staging_term_parent", "staging_trait",
            "staging_person", "staging_metadata", "staging_trait_metadata", "staging_inferred");
    private static final List<String> STAGING_TABLES = List.of("staging_term", "staging_term_parent", "staging_trait",
            "staging_person", "staging_metadata", "staging_trait_metadata", "staging_inferred", "staging_linked_metadata",
            "staging_text_source", "staging_text_citation", "staging_text_remark", "staging_text_method",
            "staging_text_subject_name", "staging_text_literal");

    private static final Observer observer = Observer.forClass(TraitStagingLoad.class);

    private final String schema;
    /** The foreign keys held back: table, constraint name, definition. */
    private final List<String[]> foreignKeys = new ArrayList<>();

    public TraitStagingLoad(ImportSchemas schemas) {
        observer.arguments("constructor", i -> i
                .notNull(schemas, "schemas"))
                .throwWhenInvalid();
        this.schema = schemas.next();
    }

    private String q(String table) {
        return schema + "." + table;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // 1. tables
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The tables of {@value #DDL} without their index, their foreign keys dropped and remembered for {@link #finish},
     * and the staging tables. Runs with {@code search_path} set to {@code next}.
     */
    public void createTables(Statement statement) throws SQLException {
        for (String ddl : DdlStatements.of(DDL)) {
            if (!DdlStatements.isIndex(ddl)) {
                statement.execute(ddl);
            }
        }
        try (ResultSet rows = statement.executeQuery("SELECT c.relname, k.conname, pg_get_constraintdef(k.oid)"
                     + " FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace n ON n.oid = c.relnamespace"
                     + " WHERE k.contype = 'f' AND n.nspname = '" + schema + "' ORDER BY c.relname, k.conname")) {
            while (rows.next()) {
                foreignKeys.add(new String[]{rows.getString(1), rows.getString(2), rows.getString(3)});
            }
        }
        for (String[] key : foreignKeys) {
            statement.execute("ALTER TABLE " + q(key[0]) + " DROP CONSTRAINT " + key[1]);
        }
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_term") + " (seq BIGINT NOT NULL, uri TEXT NOT NULL,"
                + " label TEXT, kind TEXT)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_term_parent") + " (uri TEXT NOT NULL,"
                + " parent_uri TEXT NOT NULL)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_trait") + " (trait_pk TEXT NOT NULL,"
                + " page_id BIGINT NOT NULL, resource_id INT NOT NULL, predicate TEXT NOT NULL,"
                + " value_kind CHAR(1) NOT NULL, value_term TEXT, object_page_id BIGINT, literal TEXT, measurement TEXT,"
                + " units TEXT, normal_measurement NUMERIC, normal_units TEXT, subject_name TEXT, source TEXT,"
                + " citation TEXT, method TEXT, remark TEXT, sample_size TEXT, sex TEXT, life_stage TEXT,"
                + " statistical_method TEXT)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_person") + " (seq BIGINT NOT NULL,"
                + " trait_pk TEXT NOT NULL, role CHAR(1) NOT NULL, term TEXT NOT NULL)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_metadata") + " (metadata_pk TEXT NOT NULL,"
                + " predicate TEXT NOT NULL, value_kind CHAR(1) NOT NULL, value_term TEXT, literal TEXT,"
                + " measurement TEXT, units TEXT)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_trait_metadata") + " (seq BIGINT NOT NULL,"
                + " trait_pk TEXT NOT NULL, metadata_pk TEXT NOT NULL, position INT)");
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_inferred") + " (seq BIGINT NOT NULL,"
                + " page_id BIGINT NOT NULL, trait_pk TEXT NOT NULL)");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // 2. staging
    // ---------------------------------------------------------------------------------------------------------------

    /** Streams every file of {@code csv} into staging, the resources into {@code resource}. */
    public void stage(Connection connection, TraitCsvSet csv, TraitResources resources, TraitRejections rejections)
            throws SQLException {
        MethodObserver methodObserver = observer.forMethod("stage");
        methodObserver.arguments(i -> i
                .notNull(connection, "connection")
                .notNull(csv, "csv")
                .notNull(resources, "resources")
                .notNull(rejections, "rejections"))
                .throwWhenInvalid();
        CopyManager copy = connection.unwrap(PGConnection.class).getCopyAPI();
        try {
            stageResources(connection, csv, resources, rejections);
            stageTerms(copy, csv, rejections);
            stageTermParents(copy, csv, rejections);
            stageTraits(copy, csv, rejections);
            stagePeople(copy, csv, rejections);
            stageMetadata(copy, csv, rejections);
            stageTraitMetadata(copy, csv, rejections);
            stageInferred(copy, csv, rejections);
            stageUnreadable(csv, rejections);
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read the TraitBank CSV set", e);
        }
        try (Statement statement = connection.createStatement()) {
            for (String table : COPIED_TABLES) {
                analyze(statement, table);
            }
        }
    }

    /**
     * Gives the planner the table's statistics. Every table here is created and filled inside the load's own
     * transaction, where autovacuum cannot see it, so without this the planner takes a table of millions of rows
     * for an empty one and picks nested loops that run for hours.
     */
    private void analyze(Statement statement, String table) throws SQLException {
        statement.execute("ANALYZE " + q(table));
    }

    private void stageResources(Connection connection, TraitCsvSet csv, TraitResources resources,
                                TraitRejections rejections) throws SQLException, IOException {
        Set<Integer> seen = new HashSet<>();
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.RESOURCES);
             PreparedStatement insert = connection.prepareStatement(insertResource())) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.RESOURCES);
                Integer id = TraitResources.positiveInt(rows.get("resource_id"));
                if (id == null || !seen.add(id)) {
                    rejections.reject(TraitRejections.Reason.BAD_RESOURCE_ID, TraitCsvSet.File.RESOURCES,
                            rows.describe(), null);
                    continue;
                }
                String title = rows.get("name");
                bindResource(insert, id, title == null ? placeholderTitle(id) : title, rows.get("description"),
                        TraitResources.positiveInt(rows.get("repository_id")), resources.partner(id).home(), resources);
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private String insertResource() {
        return "INSERT INTO " + q("resource") + " (id, slug, title, partner, partner_home, description, repository_id,"
                + " zenodo_record, licence, licence_origin) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    }

    private static void bindResource(PreparedStatement insert, int id, String title, @Nullable String description,
                                     @Nullable Integer repositoryId, @Nullable String home, TraitResources resources)
            throws SQLException {
        TraitResources.Licence licence = resources.licence(id);
        insert.setInt(1, id);
        insert.setString(2, NamedValues.value(EolResourceName.forResourceId(id)));
        insert.setString(3, title);
        insert.setString(4, resources.partner(id).name());
        insert.setString(5, home);
        insert.setString(6, description);
        if (repositoryId == null) {
            insert.setNull(7, Types.INTEGER);
        } else {
            insert.setInt(7, repositoryId);
        }
        insert.setString(8, licence.zenodoRecord());
        insert.setString(9, licence.licence());
        insert.setString(10, licence.origin());
    }

    private static String placeholderTitle(int id) {
        return "EOL resource " + id;
    }

    private void stageTerms(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_term"), "seq, uri, label, kind");
        long seq = 0;
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.TERMS)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.TERMS);
                String uri = rows.get("uri");
                if (uri == null) {
                    rejections.reject(TraitRejections.Reason.NO_PREDICATE, TraitCsvSet.File.TERMS, rows.describe(), null);
                    continue;
                }
                String kind = rows.get("kind");
                String upper = kind == null || kind.isBlank() ? null : kind.strip().toUpperCase(Locale.ROOT);
                if (upper != null && !TERM_KINDS.contains(upper)) {
                    rejections.change(TraitRejections.Change.UNKNOWN_TERM_KIND, rows.describe());
                    upper = null;
                }
                batch.add(String.valueOf(++seq), uri, rows.get("label"), upper);
            }
        }
        batch.flush();
    }

    private void stageTermParents(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_term_parent"), "uri, parent_uri");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.TERM_PARENTS)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.TERM_PARENTS);
                String uri = rows.get("uri");
                String parent = rows.get("parent_uri");
                if (uri == null || parent == null) {
                    rejections.reject(TraitRejections.Reason.PARENT_WITHOUT_TERM, TraitCsvSet.File.TERM_PARENTS,
                            rows.describe(), null);
                    continue;
                }
                batch.add(uri, parent);
            }
        }
        batch.flush();
    }

    /**
     * One record per row, checked in this order, the first failure naming the rejection: the key, the page, the
     * resource, the predicate, then the value. The value is, in this order of preference, another page, a term, a
     * measurement (verbatim, with its normalised value parsed) or a text; a term value's literal only repeats the
     * term's URI and is not kept.
     */
    private void stageTraits(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_trait"), "trait_pk, page_id, resource_id, predicate,"
                + " value_kind, value_term, object_page_id, literal, measurement, units, normal_measurement,"
                + " normal_units, subject_name, source, citation, method, remark, sample_size, sex, life_stage,"
                + " statistical_method");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.TRAITS)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.TRAITS);
                String resource = rows.get("resource_id");
                rejections.exported(resource);
                String[] staged = traitRow(rows, resource, rejections);
                if (staged != null) {
                    rejections.whole(resource);
                    batch.add(staged);
                }
                long read = rejections.read(TraitCsvSet.File.TRAITS);
                if (read % PROGRESS_EVERY == 0) {
                    System.out.println("  traits.csv: read " + read + " rows (" + rejections.rejectedTotal()
                            + " rejected so far)");
                }
            }
        }
        batch.flush();
    }

    private static String @Nullable [] traitRow(TraitCsvSet.Rows rows, @Nullable String resource,
                                                TraitRejections rejections) {
        String pk = rows.get("eol_pk");
        String page = rows.get("page_id");
        Integer resourceId = TraitResources.positiveInt(resource);
        String predicate = rows.get("predicate");
        TraitRejections.Reason reason = null;
        if (pk == null || !TRAIT_PK.matcher(pk).matches()) {
            reason = TraitRejections.Reason.BAD_PK;
        } else if (page == null) {
            reason = TraitRejections.Reason.NO_PAGE;
        } else if (pageId(page) == null) {
            reason = TraitRejections.Reason.BAD_PAGE_ID;
        } else if (resourceId == null) {
            reason = TraitRejections.Reason.NO_RESOURCE;
        } else if (predicate == null) {
            reason = TraitRejections.Reason.NO_PREDICATE;
        }
        String objectPage = rows.get("object_page_id");
        String valueTerm = rows.get("value_term");
        String measurement = rows.get("measurement");
        String literal = rows.get("literal");
        String normal = rows.get("normal_measurement");
        String kind = objectPage != null ? "P" : valueTerm != null ? "T" : measurement != null ? "M"
                : literal != null ? "L" : null;
        if (reason == null && kind == null) {
            reason = TraitRejections.Reason.NO_VALUE;
        } else if (reason == null && "P".equals(kind) && pageId(objectPage) == null) {
            reason = TraitRejections.Reason.BAD_PAGE_ID;
        } else if (reason == null && "M".equals(kind) && normal != null && number(normal) == null) {
            reason = TraitRejections.Reason.UNPARSEABLE_NORMAL_MEASUREMENT;
        }
        if (reason != null) {
            rejections.reject(reason, TraitCsvSet.File.TRAITS, rows.describe(), resource);
            return null;
        }
        boolean isMeasurement = "M".equals(kind);
        return new String[]{pk.toLowerCase(Locale.ROOT), page, String.valueOf(resourceId), predicate, kind,
                "T".equals(kind) ? valueTerm : null,
                "P".equals(kind) ? objectPage : null,
                "L".equals(kind) ? literal : null,
                isMeasurement ? measurement : null,
                isMeasurement ? rows.get("units") : null,
                isMeasurement && normal != null ? number(normal) : null,
                isMeasurement ? rows.get("normal_units") : null,
                withoutMarkup(rows.get("scientific_name")), rows.get("source"), rows.get("citation"),
                rows.get("method"), rows.get("remarks"), rows.get("sample_size"), rows.get("sex"),
                rows.get("life_stage"), rows.get("statistical_method")};
    }

    private void stagePeople(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_person"), "seq, trait_pk, role, term");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.PEOPLE)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.PEOPLE);
                String pk = rows.get("eol_pk");
                String role = rows.get("role") == null ? null : ROLES.get(rows.get("role"));
                String term = rows.get("term");
                if (role == null || term == null) {
                    rejections.reject(TraitRejections.Reason.BAD_ROLE, TraitCsvSet.File.PEOPLE, rows.describe(), null);
                } else if (pk == null) {
                    rejections.reject(TraitRejections.Reason.LINK_WITHOUT_RECORD, TraitCsvSet.File.PEOPLE,
                            rows.describe(), null);
                } else {
                    batch.add(String.valueOf(rejections.read(TraitCsvSet.File.PEOPLE)), pk.toLowerCase(Locale.ROOT),
                            role, term);
                }
            }
        }
        batch.flush();
    }

    private void stageMetadata(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_metadata"), "metadata_pk, predicate, value_kind, value_term,"
                + " literal, measurement, units");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.METADATA)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.METADATA);
                String pk = rows.get("eol_pk");
                String predicate = rows.get("predicate");
                String valueTerm = rows.get("value_term");
                String measurement = rows.get("measurement");
                String literal = rows.get("literal");
                String kind = valueTerm != null ? "T" : measurement != null ? "M" : literal != null ? "L" : null;
                TraitRejections.Reason reason = null;
                if (pk == null || pk.length() > MAX_METADATA_PK || !METADATA_PK.matcher(pk).matches()) {
                    reason = TraitRejections.Reason.BAD_PK;
                } else if (predicate == null) {
                    reason = TraitRejections.Reason.NO_PREDICATE;
                } else if (kind == null) {
                    reason = TraitRejections.Reason.NO_VALUE;
                }
                if (reason != null) {
                    rejections.reject(reason, TraitCsvSet.File.METADATA, rows.describe(), null);
                    continue;
                }
                batch.add(pk.toLowerCase(Locale.ROOT), predicate, kind, "T".equals(kind) ? valueTerm : null,
                        "L".equals(kind) ? literal : null, "M".equals(kind) ? measurement : null,
                        "M".equals(kind) ? rows.get("units") : null);
            }
        }
        batch.flush();
    }

    private void stageTraitMetadata(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_trait_metadata"), "seq, trait_pk, metadata_pk, position");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.TRAIT_METADATA)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.TRAIT_METADATA);
                String trait = rows.get("trait_pk");
                String metadata = rows.get("metadata_pk");
                if (trait == null || metadata == null) {
                    rejections.reject(TraitRejections.Reason.LINK_WITHOUT_RECORD, TraitCsvSet.File.TRAIT_METADATA,
                            rows.describe(), null);
                    continue;
                }
                String written = rows.get("position");
                Long position = pageId(written);
                boolean usable = position != null && position <= Integer.MAX_VALUE;
                if (written != null && !usable) {
                    rejections.change(TraitRejections.Change.BAD_POSITION, rows.describe());
                }
                batch.add(String.valueOf(rejections.read(TraitCsvSet.File.TRAIT_METADATA)),
                        trait.toLowerCase(Locale.ROOT), metadata.toLowerCase(Locale.ROOT),
                        usable ? String.valueOf(position) : null);
            }
        }
        batch.flush();
    }

    private void stageInferred(CopyManager copy, TraitCsvSet csv, TraitRejections rejections)
            throws SQLException, IOException {
        CopyBatch batch = new CopyBatch(copy, q("staging_inferred"), "seq, page_id, trait_pk");
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.INFERRED)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.INFERRED);
                String page = rows.get("page_id");
                String trait = rows.get("trait_pk");
                if (page == null || pageId(page) == null) {
                    rejections.reject(TraitRejections.Reason.BAD_PAGE_ID, TraitCsvSet.File.INFERRED, rows.describe(),
                            null);
                } else if (trait == null) {
                    rejections.reject(TraitRejections.Reason.INFERRED_WITHOUT_RECORD, TraitCsvSet.File.INFERRED,
                            rows.describe(), null);
                } else {
                    batch.add(String.valueOf(rejections.read(TraitCsvSet.File.INFERRED)), page,
                            trait.toLowerCase(Locale.ROOT));
                }
            }
        }
        batch.flush();
    }

    private static void stageUnreadable(TraitCsvSet csv, TraitRejections rejections) throws IOException {
        try (TraitCsvSet.Rows rows = csv.rows(TraitCsvSet.File.UNREADABLE)) {
            while (rows.next()) {
                rejections.countRead(TraitCsvSet.File.UNREADABLE);
                rejections.reject(TraitRejections.Reason.UNREADABLE, TraitCsvSet.File.UNREADABLE, rows.describe(), null);
            }
        }
    }

    /** {@code value} when it is a page id, or any count (digits, fitting a {@code BIGINT}); null otherwise. */
    private static @Nullable Long pageId(@Nullable String value) {
        if (value == null || value.isEmpty() || value.length() > 18 || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return null;
        }
        return Long.parseLong(value);
    }

    /**
     * {@code value} as Postgres reads a number, or null when it is not one. A fraction {@code a/b} (EOL writes some
     * normalised measurements so, e.g. {@code 67/15625000000}) is read as its decimal value, to 34 significant digits.
     */
    private static @Nullable String number(String value) {
        try {
            Matcher fraction = FRACTION.matcher(value);
            if (!fraction.matches()) {
                return new BigDecimal(value.strip()).toPlainString();
            }
            BigDecimal denominator = new BigDecimal(fraction.group(2));
            return denominator.signum() == 0 ? null : new BigDecimal(fraction.group(1))
                    .divide(denominator, MathContext.DECIMAL128).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            // A rejection, not a failure: the caller counts it as unparseable-normal-measurement.
            return null;
        }
    }

    /** The source's scientific name without markup, as the record stores it; null when nothing is left. */
    private static @Nullable String withoutMarkup(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String stripped = MARKUP.matcher(text).replaceAll("").strip();
        return stripped.isEmpty() ? null : stripped;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // 3. keyed inserts
    // ---------------------------------------------------------------------------------------------------------------

    /** Resolves the staged rows into the release's tables, counting every row left out. */
    public void insertKeyed(Connection connection, Statement statement, TraitResources resources,
                            TraitRejections rejections) throws SQLException {
        MethodObserver methodObserver = observer.forMethod("insertKeyed");
        methodObserver.arguments(i -> i
                .notNull(connection, "connection")
                .notNull(statement, "statement")
                .notNull(resources, "resources")
                .notNull(rejections, "rejections"))
                .throwWhenInvalid();
        statement.execute("CREATE UNLOGGED TABLE " + q("staging_linked_metadata") + " AS SELECT DISTINCT tm.metadata_pk"
                + " FROM " + q("staging_trait_metadata") + " tm JOIN " + q("staging_trait") + " t"
                + " ON t.trait_pk = tm.trait_pk");
        analyze(statement, "staging_linked_metadata");
        rejectEach(connection, rejections, TraitRejections.Reason.METADATA_WITHOUT_RECORD, TraitCsvSet.File.METADATA,
                "SELECT 'metadata.csv: eol_pk=' || m.metadata_pk FROM " + q("staging_metadata") + " m WHERE NOT EXISTS"
                        + " (SELECT 1 FROM " + q("staging_linked_metadata") + " l WHERE l.metadata_pk = m.metadata_pk)"
                        + " ORDER BY m.metadata_pk");

        placeholderResources(connection, resources, rejections);
        terms(connection, statement, rejections);
        analyze(statement, "term");
        analyze(statement, "resource");
        texts(statement);
        System.out.println("  terms, resources and texts resolved");

        statement.execute("INSERT INTO " + q("trait") + " (trait_pk, page_id, resource_id, predicate_id, value_kind,"
                + " value_term_id, object_page_id, literal_id, measurement, units_id, normal_measurement,"
                + " normal_units_id, subject_name_id, source_id, citation_id, remark_id, method_id, sample_size, sex_id,"
                + " life_stage_id, statistical_method_id)"
                + " SELECT s.trait_pk, s.page_id, s.resource_id, pt.id, s.value_kind, vt.id, s.object_page_id, l.id,"
                + " s.measurement, ut.id, s.normal_measurement, nut.id, sn.id, so.id, c.id, r.id, me.id, s.sample_size,"
                + " sx.id, ls.id, sm.id"
                + " FROM " + q("staging_trait") + " s"
                + " JOIN " + q("term") + " pt ON pt.uri = s.predicate"
                + termJoin("vt", "s.value_term") + termJoin("ut", "s.units") + termJoin("nut", "s.normal_units")
                + termJoin("sx", "s.sex") + termJoin("ls", "s.life_stage") + termJoin("sm", "s.statistical_method")
                + textJoin("literal", "l", "s.literal") + textJoin("subject_name", "sn", "s.subject_name")
                + textJoin("source", "so", "s.source") + textJoin("citation", "c", "s.citation")
                + textJoin("remark", "r", "s.remark") + textJoin("method", "me", "s.method"));
        analyze(statement, "trait");
        System.out.println("  records inserted");

        rejectEach(connection, rejections, TraitRejections.Reason.LINK_WITHOUT_RECORD, TraitCsvSet.File.PEOPLE,
                "SELECT 'trait_people.csv: eol_pk=' || p.trait_pk || ', role=' || p.role || ', term=' || p.term FROM "
                        + q("staging_person") + " p WHERE NOT EXISTS (SELECT 1 FROM " + q("trait")
                        + " t WHERE t.trait_pk = p.trait_pk) ORDER BY p.seq");
        statement.execute("INSERT INTO " + q("trait_person") + " (trait_id, role, term_id)"
                + " SELECT DISTINCT t.id, p.role, tm.id FROM " + q("staging_person") + " p"
                + " JOIN " + q("trait") + " t ON t.trait_pk = p.trait_pk JOIN " + q("term") + " tm ON tm.uri = p.term");
        analyze(statement, "trait_person");

        statement.execute("INSERT INTO " + q("metadata") + " (metadata_pk, predicate_id, value_kind, value_term_id,"
                + " literal_id, measurement, units_id)"
                + " SELECT m.metadata_pk, pt.id, m.value_kind, vt.id, l.id, m.measurement, ut.id"
                + " FROM " + q("staging_metadata") + " m"
                + " JOIN " + q("staging_linked_metadata") + " k ON k.metadata_pk = m.metadata_pk"
                + " JOIN " + q("term") + " pt ON pt.uri = m.predicate"
                + termJoin("vt", "m.value_term") + termJoin("ut", "m.units") + textJoin("literal", "l", "m.literal"));

        analyze(statement, "metadata");
        rejectEach(connection, rejections, TraitRejections.Reason.LINK_WITHOUT_RECORD, TraitCsvSet.File.TRAIT_METADATA,
                "SELECT 'trait_metadata.csv: trait_pk=' || s.trait_pk || ', metadata_pk=' || s.metadata_pk FROM "
                        + q("staging_trait_metadata") + " s WHERE NOT EXISTS (SELECT 1 FROM " + q("trait")
                        + " t WHERE t.trait_pk = s.trait_pk) OR NOT EXISTS (SELECT 1 FROM " + q("metadata")
                        + " m WHERE m.metadata_pk = s.metadata_pk) ORDER BY s.seq");
        statement.execute("INSERT INTO " + q("trait_metadata") + " (trait_id, metadata_id, ordinal)"
                + " SELECT trait_id, metadata_id,"
                + " (row_number() OVER (PARTITION BY trait_id ORDER BY position NULLS LAST, seq) - 1)::SMALLINT"
                + " FROM (SELECT DISTINCT ON (t.id, m.id) t.id AS trait_id, m.id AS metadata_id, s.position, s.seq"
                + " FROM " + q("staging_trait_metadata") + " s JOIN " + q("trait") + " t ON t.trait_pk = s.trait_pk"
                + " JOIN " + q("metadata") + " m ON m.metadata_pk = s.metadata_pk"
                + " ORDER BY t.id, m.id, s.position NULLS LAST, s.seq) d");

        analyze(statement, "trait_metadata");
        rejectEach(connection, rejections, TraitRejections.Reason.INFERRED_WITHOUT_RECORD, TraitCsvSet.File.INFERRED,
                "SELECT 'inferred.csv: page_id=' || s.page_id || ', trait_pk=' || s.trait_pk FROM "
                        + q("staging_inferred") + " s WHERE NOT EXISTS (SELECT 1 FROM " + q("trait")
                        + " t WHERE t.trait_pk = s.trait_pk) ORDER BY s.seq");
        statement.execute("INSERT INTO " + q("inferred") + " (page_id, trait_id) SELECT DISTINCT s.page_id, t.id FROM "
                + q("staging_inferred") + " s JOIN " + q("trait") + " t ON t.trait_pk = s.trait_pk");
        System.out.println("  links inserted");
    }

    private String termJoin(String alias, String uri) {
        return " LEFT JOIN " + q("term") + " " + alias + " ON " + alias + ".uri = " + uri;
    }

    private String textJoin(String table, String alias, String text) {
        return " LEFT JOIN " + q("staging_text_" + table) + " " + alias + " ON " + alias + ".hash = md5(" + text + ")"
                + " AND " + alias + ".text = " + text;
    }

    /** A resource for every id a record uses that {@code resources.csv} lacks, so every fact still names a source. */
    private void placeholderResources(Connection connection, TraitResources resources, TraitRejections rejections)
            throws SQLException {
        List<Integer> missing = new ArrayList<>();
        try (Statement select = connection.createStatement();
             ResultSet rows = select.executeQuery("SELECT DISTINCT s.resource_id FROM " + q("staging_trait") + " s"
                     + " WHERE NOT EXISTS (SELECT 1 FROM " + q("resource") + " r WHERE r.id = s.resource_id)"
                     + " ORDER BY 1")) {
            while (rows.next()) {
                missing.add(rows.getInt(1));
            }
        }
        try (PreparedStatement insert = connection.prepareStatement(insertResource())) {
            for (Integer id : missing) {
                String home = resources.partner(id).home();
                bindResource(insert, id, placeholderTitle(id), null, null, home == null ? EOL_RESOURCE_PAGE + id : home,
                        resources);
                insert.addBatch();
                rejections.add(TraitRejections.Addition.PLACEHOLDER_RESOURCE, "resource " + id);
            }
            insert.executeBatch();
        }
    }

    /**
     * The terms of {@code terms.csv} (the first row of a URI wins), then a label-less term for every URI an imported
     * record, person or metadata uses that it lacks, then the broader-term links whose two terms both exist.
     */
    private void terms(Connection connection, Statement statement, TraitRejections rejections) throws SQLException {
        statement.execute("INSERT INTO " + q("term") + " (slug, uri, label, kind)"
                + " SELECT " + TERM_SLUG.formatted("uri") + ", uri, label, kind FROM (SELECT DISTINCT ON (uri) uri, label,"
                + " kind FROM " + q("staging_term") + " ORDER BY uri, seq) t");
        String used = "SELECT predicate AS uri FROM " + q("staging_trait")
                + uses("value_term", "staging_trait") + uses("units", "staging_trait")
                + uses("normal_units", "staging_trait") + uses("sex", "staging_trait")
                + uses("life_stage", "staging_trait") + uses("statistical_method", "staging_trait")
                + " UNION SELECT p.term FROM " + q("staging_person") + " p WHERE EXISTS (SELECT 1 FROM "
                + q("staging_trait") + " t WHERE t.trait_pk = p.trait_pk)"
                + " UNION SELECT m.predicate FROM " + q("staging_metadata") + " m JOIN " + q("staging_linked_metadata")
                + " k ON k.metadata_pk = m.metadata_pk"
                + " UNION SELECT m.value_term FROM " + q("staging_metadata") + " m JOIN " + q("staging_linked_metadata")
                + " k ON k.metadata_pk = m.metadata_pk"
                + " UNION SELECT m.units FROM " + q("staging_metadata") + " m JOIN " + q("staging_linked_metadata")
                + " k ON k.metadata_pk = m.metadata_pk";
        try (Statement insert = connection.createStatement();
             ResultSet added = insert.executeQuery("INSERT INTO " + q("term") + " (slug, uri)"
                     + " SELECT " + TERM_SLUG.formatted("u.uri") + ", u.uri FROM (" + used + ") u"
                     + " WHERE u.uri IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + q("term") + " t WHERE t.uri = u.uri)"
                     + " ORDER BY u.uri RETURNING uri")) {
            while (added.next()) {
                rejections.add(TraitRejections.Addition.ADDED_TERM, added.getString(1));
            }
        }
        rejectEach(connection, rejections, TraitRejections.Reason.PARENT_WITHOUT_TERM, TraitCsvSet.File.TERM_PARENTS,
                "SELECT 'term_parents.csv: uri=' || s.uri || ', parent_uri=' || s.parent_uri FROM "
                        + q("staging_term_parent") + " s WHERE NOT EXISTS (SELECT 1 FROM " + q("term")
                        + " t WHERE t.uri = s.uri) OR NOT EXISTS (SELECT 1 FROM " + q("term")
                        + " p WHERE p.uri = s.parent_uri)");
        statement.execute("INSERT INTO " + q("term_parent") + " (term_id, parent_id) SELECT DISTINCT t.id, p.id FROM "
                + q("staging_term_parent") + " s JOIN " + q("term") + " t ON t.uri = s.uri JOIN " + q("term")
                + " p ON p.uri = s.parent_uri");
    }

    private String uses(String column, String table) {
        return " UNION SELECT " + column + " FROM " + q(table);
    }

    /**
     * Each text table filled with the distinct texts the imported rows use, grouped by {@code md5(text)} and then
     * the text itself; the staging copy keeps the hash, so the keyed inserts find a text's id by hash and text.
     */
    private void texts(Statement statement) throws SQLException {
        for (String table : TEXT_TABLES) {
            String source = switch (table) {
                case "subject_name" -> "SELECT subject_name AS x FROM " + q("staging_trait");
                case "literal" -> "SELECT literal AS x FROM " + q("staging_trait") + " UNION ALL SELECT m.literal FROM "
                        + q("staging_metadata") + " m JOIN " + q("staging_linked_metadata")
                        + " k ON k.metadata_pk = m.metadata_pk";
                default -> "SELECT " + table + " AS x FROM " + q("staging_trait");
            };
            String staged = q("staging_text_" + table);
            statement.execute("CREATE UNLOGGED TABLE " + staged + " AS SELECT (row_number() OVER ())::INT AS id, hash,"
                    + " text FROM (SELECT md5(x) AS hash, x AS text FROM (" + source + ") v WHERE x IS NOT NULL"
                    + " GROUP BY md5(x), x) d");
            statement.execute("INSERT INTO " + q(table) + " (id, text) OVERRIDING SYSTEM VALUE SELECT id, text FROM "
                    + staged);
            statement.execute("SELECT setval(pg_get_serial_sequence('" + q(table) + "', 'id'), max(id)) FROM "
                    + q(table) + " HAVING max(id) IS NOT NULL");
            statement.execute("ANALYZE " + staged);
        }
    }

    /** Counts each row {@code sql} selects (its one column describes the row) as left out for {@code reason}. */
    private static void rejectEach(Connection connection, TraitRejections rejections, TraitRejections.Reason reason,
                                   TraitCsvSet.File file, String sql) throws SQLException {
        try (Statement select = connection.createStatement()) {
            select.setFetchSize(FETCH);
            try (ResultSet rows = select.executeQuery(sql)) {
                while (rows.next()) {
                    rejections.reject(reason, file, rows.getString(1), null);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // 4. finish
    // ---------------------------------------------------------------------------------------------------------------

    /** Restores the foreign keys (each validated in one pass), creates the index, analyzes, drops the staging tables. */
    public void finish(Statement statement) throws SQLException {
        for (String[] key : foreignKeys) {
            statement.execute("ALTER TABLE " + q(key[0]) + " ADD CONSTRAINT " + key[1] + " " + key[2]);
        }
        for (String ddl : DdlStatements.of(DDL)) {
            if (DdlStatements.isIndex(ddl)) {
                statement.execute(ddl);
            }
        }
        dropStaging(statement);
        for (String table : List.of("resource", "term", "term_parent", "trait", "trait_person", "metadata",
                "trait_metadata", "inferred")) {
            statement.execute("ANALYZE " + q(table));
        }
    }

    public void dropStaging(Statement statement) throws SQLException {
        for (String table : STAGING_TABLES) {
            statement.execute("DROP TABLE IF EXISTS " + q(table));
        }
    }
}
