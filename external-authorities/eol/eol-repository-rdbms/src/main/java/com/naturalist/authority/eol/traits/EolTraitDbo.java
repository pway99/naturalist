package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Row of {@code eol_traits.trait}, which holds only fixed-width columns and numeric references: terms as
 * {@code term.id}, the resource as EOL's own id, and each text as an id into its text table. The DBO carries the
 * term URIs, the texts, the people (from {@code trait_person}) and the metadata names (from {@code trait_metadata},
 * in order) beside them: joined and aggregated by the mapper's one select (read), so {@link #toEntity()} needs no
 * further read, and resolved or written by the adapter (write).
 */
@DboSchema(table = "trait", primaryKey = "id", unique = {"trait_pk"},
        foreignKeys = {
                @Fk(columns = "resource_id", references = "resource(id)"),
                @Fk(columns = "predicate_id", references = "term(id)"),
                @Fk(columns = "value_term_id", references = "term(id)"),
                @Fk(columns = "literal_id", references = "literal(id)"),
                @Fk(columns = "units_id", references = "term(id)"),
                @Fk(columns = "normal_units_id", references = "term(id)"),
                @Fk(columns = "subject_name_id", references = "subject_name(id)"),
                @Fk(columns = "source_id", references = "source(id)"),
                @Fk(columns = "citation_id", references = "citation(id)"),
                @Fk(columns = "remark_id", references = "remark(id)"),
                @Fk(columns = "method_id", references = "method(id)"),
                @Fk(columns = "sex_id", references = "term(id)"),
                @Fk(columns = "life_stage_id", references = "term(id)"),
                @Fk(columns = "statistical_method_id", references = "term(id)")},
        entity = EolTrait.class)
final class EolTraitDbo implements Dbo {
    Long id;                   // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String traitPk;            // the slug, e.g. r573-pk211621440 or 32 hex
    Long pageId;
    Integer resourceId;        // EOL's resource id
    String valueKind;          // T, M, L or P (EolTraitValueColumns)
    Long objectPageId;
    String measurement;
    BigDecimal normalMeasurement;
    String sampleSize;
    // stored references, set by the adapter before a write
    Integer predicateId;
    Integer valueTermId;
    Integer unitsId;
    Integer normalUnitsId;
    Integer sexId;
    Integer lifeStageId;
    Integer statisticalMethodId;
    Integer literalId;
    Integer subjectNameId;
    Integer sourceId;
    Integer citationId;
    Integer remarkId;
    Integer methodId;
    // term URIs: joined projections (read) / what the adapter resolves (write)
    String predicateUri;
    String valueTermUri;
    String unitsUri;
    String normalUnitsUri;
    String sexUri;
    String lifeStageUri;
    String statisticalMethodUri;
    // texts: joined projections (read) / what the adapter writes into the text tables (write)
    String literal;
    String scientificName;
    String source;
    String citation;
    String method;
    String remarks;
    // links: aggregated projections (read, EolTraitLists) / what the adapter links (write)
    String compilers;
    String contributors;
    String determinedBy;
    String metadata;
    List<String> compilerUris;
    List<String> contributorUris;
    List<String> determinedByUris;
    List<String> metadataNames;

    private static final Observer observer = Observer.forClass(EolTraitDbo.class);

    static EolTraitDbo from(EolTrait t) {
        observer.arguments("from", i -> i
                .namedEntity(t, "t"))
                .throwWhenInvalid();
        EolTraitDbo d = new EolTraitDbo();
        d.traitPk = NamedValues.value(t.name());
        d.pageId = Long.valueOf(NamedValues.value(t.page()));
        d.resourceId = t.resource().resourceId();
        d.predicateUri = NamedValues.value(t.predicate());
        EolTraitValueColumns columns = EolTraitValueColumns.of(t.value());
        d.valueKind = columns.kind();
        d.valueTermUri = columns.termUri();
        d.objectPageId = columns.pageId();
        d.literal = columns.literal();
        d.measurement = columns.measurement();
        d.unitsUri = columns.unitsUri();
        d.normalMeasurement = columns.normal();
        d.normalUnitsUri = columns.normalUnitsUri();
        d.scientificName = t.scientificName();
        d.source = t.source();
        d.citation = t.citation();
        d.method = t.method();
        d.remarks = t.remarks();
        d.sampleSize = t.sampleSize();
        d.sexUri = NamedValues.value(t.sex());
        d.lifeStageUri = NamedValues.value(t.lifeStage());
        d.statisticalMethodUri = NamedValues.value(t.statisticalMethod());
        d.compilerUris = t.compilers().stream().map(EolTermUri::value).toList();
        d.contributorUris = t.contributors().stream().map(EolTermUri::value).toList();
        d.determinedByUris = t.determinedBy().stream().map(EolTermUri::value).toList();
        d.metadataNames = t.metadata().stream().map(EolMetadataName::value).toList();
        return d;
    }

    /** Every term URI the record refers to, people included, for the adapter to resolve to ids in one read. */
    List<String> termUris() {
        List<String> uris = new ArrayList<>();
        uris.add(predicateUri);
        for (String uri : new String[]{valueTermUri, unitsUri, normalUnitsUri, sexUri, lifeStageUri,
                statisticalMethodUri}) {
            if (uri != null) uris.add(uri);
        }
        uris.addAll(compilerUris);
        uris.addAll(contributorUris);
        uris.addAll(determinedByUris);
        return uris;
    }

    /** Sets the stored term references from {@code termIds}, URI to id, which holds every URI of {@link #termUris}. */
    void referTo(Map<String, Integer> termIds) {
        observer.arguments("referTo", i -> i
                .notNull(termIds, "termIds"))
                .throwWhenInvalid();
        predicateId = termIds.get(predicateUri);
        valueTermId = idOf(valueTermUri, termIds);
        unitsId = idOf(unitsUri, termIds);
        normalUnitsId = idOf(normalUnitsUri, termIds);
        sexId = idOf(sexUri, termIds);
        lifeStageId = idOf(lifeStageUri, termIds);
        statisticalMethodId = idOf(statisticalMethodUri, termIds);
    }

    private static Integer idOf(String uri, Map<String, Integer> termIds) {
        return uri == null ? null : termIds.get(uri);
    }

    EolTrait toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolTrait(
                EolTraitName.of(traitPk),
                pageId == null ? null : EolPageId.of(String.valueOf(pageId)),
                resourceId == null ? null : EolResourceName.of("resource-" + resourceId),
                termOrNull(predicateUri),
                valueColumns().toValue(),
                scientificName,
                source,
                citation,
                method,
                remarks,
                sampleSize,
                termOrNull(sexUri),
                termOrNull(lifeStageUri),
                termOrNull(statisticalMethodUri),
                termSet(compilers),
                termSet(contributors),
                termSet(determinedBy),
                EolTraitLists.split(metadata).stream().map(EolMetadataName::of).toList());
    }

    private EolTraitValueColumns valueColumns() {
        return new EolTraitValueColumns(valueKind, valueTermUri, objectPageId, literal, measurement, unitsUri,
                normalMeasurement, normalUnitsUri);
    }

    private static EolTermUri termOrNull(String uri) {
        return uri == null ? null : EolTermUri.of(uri);
    }

    private static Set<EolTermUri> termSet(String aggregated) {
        Set<EolTermUri> terms = new LinkedHashSet<>();
        EolTraitLists.split(aggregated).forEach(uri -> terms.add(EolTermUri.of(uri)));
        return terms;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(traitPk, "traitPk")
                .maxLength(traitPk, 32, "traitPk")
                .atLeast(pageId, 1L, "pageId")
                .atLeast(resourceId, 1, "resourceId")
                .notBlank(predicateUri, "predicateUri")
                .isTrue(EolTraitValueColumns.isTraitKind(valueKind), "valueKind")
                .isTrue(valueColumns().matchesKind(), "valueMatchesKind");
    }
}
