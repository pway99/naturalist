package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Row of {@code eol_traits.metadata}. Terms are stored as {@code term.id} references and the literal as a
 * {@code literal.id}; the DBO carries the term URIs and the literal's text beside them, joined in by the mapper's
 * select (read) and resolved to ids by the adapter (write). {@code value_kind} is {@code T}, {@code M} or {@code L}:
 * metadata never states a page.
 */
@DboSchema(table = "metadata", primaryKey = "id", unique = {"metadata_pk"},
        foreignKeys = {
                @Fk(columns = "predicate_id", references = "term(id)"),
                @Fk(columns = "value_term_id", references = "term(id)"),
                @Fk(columns = "literal_id", references = "literal(id)"),
                @Fk(columns = "units_id", references = "term(id)"),
                @Fk(columns = "normal_units_id", references = "term(id)")},
        entity = EolTraitMetadata.class)
final class EolTraitMetadataDbo implements Dbo {
    Integer id;                // numeric identity anchor (INT IDENTITY); null before insert.
    String metadataPk;         // the slug, e.g. reference-145775814
    String valueKind;          // T, M or L (EolTraitValueColumns)
    String measurement;
    BigDecimal normalMeasurement;
    // stored references, set by the adapter before a write
    Integer predicateId;
    Integer valueTermId;
    Integer literalId;
    Integer unitsId;
    Integer normalUnitsId;
    // joined projections (read) / what the adapter resolves (write)
    String predicateUri;
    String valueTermUri;
    String literal;
    String unitsUri;
    String normalUnitsUri;

    private static final Observer observer = Observer.forClass(EolTraitMetadataDbo.class);

    static EolTraitMetadataDbo from(EolTraitMetadata m) {
        observer.arguments("from", i -> i
                .namedEntity(m, "m"))
                .throwWhenInvalid();
        EolTraitMetadataDbo d = new EolTraitMetadataDbo();
        d.metadataPk = NamedValues.value(m.name());
        d.predicateUri = NamedValues.value(m.predicate());
        EolTraitValueColumns columns = EolTraitValueColumns.of(m.value());
        d.valueKind = columns.kind();
        d.valueTermUri = columns.termUri();
        d.literal = columns.literal();
        d.measurement = columns.measurement();
        d.unitsUri = columns.unitsUri();
        d.normalMeasurement = columns.normal();
        d.normalUnitsUri = columns.normalUnitsUri();
        return d;
    }

    /** Every term URI the row refers to, for the adapter to resolve to ids in one read. */
    List<String> termUris() {
        List<String> uris = new ArrayList<>();
        uris.add(predicateUri);
        if (valueTermUri != null) uris.add(valueTermUri);
        if (unitsUri != null) uris.add(unitsUri);
        if (normalUnitsUri != null) uris.add(normalUnitsUri);
        return uris;
    }

    /** Sets the stored term references from {@code termIds}, URI to id, which holds every URI of {@link #termUris}. */
    void referTo(Map<String, Integer> termIds) {
        observer.arguments("referTo", i -> i
                .notNull(termIds, "termIds"))
                .throwWhenInvalid();
        predicateId = termIds.get(predicateUri);
        valueTermId = valueTermUri == null ? null : termIds.get(valueTermUri);
        unitsId = unitsUri == null ? null : termIds.get(unitsUri);
        normalUnitsId = normalUnitsUri == null ? null : termIds.get(normalUnitsUri);
    }

    EolTraitMetadata toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        EolTraitValueColumns columns = new EolTraitValueColumns(valueKind, valueTermUri, null, literal, measurement,
                unitsUri, normalMeasurement, normalUnitsUri);
        return new EolTraitMetadata(
                EolMetadataName.of(metadataPk),
                predicateUri == null ? null : EolTermUri.of(predicateUri),
                columns.toValue());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(metadataPk, "metadataPk")
                .maxLength(metadataPk, 40, "metadataPk")
                .notBlank(predicateUri, "predicateUri")
                .isTrue(EolTraitValueColumns.isMetadataKind(valueKind), "valueKind")
                .isTrue(new EolTraitValueColumns(valueKind, valueTermUri, null, literal, measurement, unitsUri,
                        normalMeasurement, normalUnitsUri).matchesKind(), "valueMatchesKind");
    }
}
