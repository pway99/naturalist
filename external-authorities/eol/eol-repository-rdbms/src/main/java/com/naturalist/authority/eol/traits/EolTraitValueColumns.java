package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Set;

/**
 * How an {@link EolTraitValue} is stored: one {@code value_kind} letter and the nullable columns that kind uses.
 * {@code T} a term ({@code value_term_id}), {@code M} a measurement ({@code measurement} verbatim, {@code units_id},
 * {@code normal_measurement}, {@code normal_units_id}), {@code L} free text ({@code literal_id}), {@code P} another
 * EOL page ({@code object_page_id}). Terms are carried as URIs and the literal as its text; the mappers join or
 * resolve the ids.
 */
final class EolTraitValueColumns {

    static final String TERM = "T";
    static final String MEASUREMENT = "M";
    static final String LITERAL = "L";
    static final String PAGE = "P";

    private static final Observer observer = Observer.forClass(EolTraitValueColumns.class);

    private static final Set<String> TRAIT_KINDS = Set.of(TERM, MEASUREMENT, LITERAL, PAGE);
    private static final Set<String> METADATA_KINDS = Set.of(TERM, MEASUREMENT, LITERAL);

    final @Nullable String kind;
    final @Nullable String termUri;
    final @Nullable Long pageId;
    final @Nullable String literal;
    final @Nullable String measurement;
    final @Nullable String unitsUri;
    final @Nullable BigDecimal normal;
    final @Nullable String normalUnitsUri;

    EolTraitValueColumns(@Nullable String kind, @Nullable String termUri, @Nullable Long pageId,
                         @Nullable String literal, @Nullable String measurement, @Nullable String unitsUri,
                         @Nullable BigDecimal normal, @Nullable String normalUnitsUri) {
        this.kind = kind;
        this.termUri = termUri;
        this.pageId = pageId;
        this.literal = literal;
        this.measurement = measurement;
        this.unitsUri = unitsUri;
        this.normal = normal;
        this.normalUnitsUri = normalUnitsUri;
    }

    /** The columns of a value its record's {@code from} has already observed valid. */
    static EolTraitValueColumns of(EolTraitValue value) {
        observer.arguments("of", i -> i
                .valueObject(value, "value"))
                .throwWhenInvalid();
        return switch (value) {
            case EolTraitValue.TermValue term ->
                new EolTraitValueColumns(TERM, NamedValues.value(term.term()), null, null, null, null, null, null);
            case EolTraitValue.Measurement m -> new EolTraitValueColumns(MEASUREMENT, null, null, null, m.measurement(),
                    NamedValues.value(m.units()), m.normal(), NamedValues.value(m.normalUnits()));
            case EolTraitValue.Literal text ->
                new EolTraitValueColumns(LITERAL, null, null, text.text(), null, null, null, null);
            case EolTraitValue.PageValue page -> new EolTraitValueColumns(PAGE, null,
                    Long.valueOf(NamedValues.value(page.page())), null, null, null, null, null);
        };
    }

    static boolean isTraitKind(@Nullable String kind) {
        return kind != null && TRAIT_KINDS.contains(kind);
    }

    static boolean isMetadataKind(@Nullable String kind) {
        return kind != null && METADATA_KINDS.contains(kind);
    }

    /** True when exactly the columns the kind uses are set: a value, and nothing of another kind. */
    boolean matchesKind() {
        if (kind == null) return false;
        return switch (kind) {
            case TERM -> termUri != null && pageId == null && literal == null && noMeasurement();
            case MEASUREMENT -> measurement != null && termUri == null && pageId == null && literal == null;
            case LITERAL -> literal != null && termUri == null && pageId == null && noMeasurement();
            case PAGE -> pageId != null && termUri == null && literal == null && noMeasurement();
            default -> false;
        };
    }

    private boolean noMeasurement() {
        return measurement == null && unitsUri == null && normal == null && normalUnitsUri == null;
    }

    /**
     * The value the kind names, built from its columns as stored (permissive, C1): a missing column makes an invalid
     * value for the consumer to observe, and an unknown kind gives null.
     */
    @Nullable
    EolTraitValue toValue() {
        if (kind == null) return null;
        return switch (kind) {
            case TERM -> EolTraitValue.TermValue.of(termUri == null ? null : EolTermUri.of(termUri));
            case MEASUREMENT -> EolTraitValue.Measurement.of(measurement,
                    unitsUri == null ? null : EolTermUri.of(unitsUri), normal,
                    normalUnitsUri == null ? null : EolTermUri.of(normalUnitsUri));
            case LITERAL -> EolTraitValue.Literal.of(literal);
            case PAGE -> EolTraitValue.PageValue.of(pageId == null ? null : EolPageId.of(String.valueOf(pageId)));
            default -> null;
        };
    }
}
