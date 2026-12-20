package com.naturalist.soil.observation;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link ReportedRecommendation} — a surrogate-UUID {@code Entity}. The
 * sealed {@link RecommendedAmount} value object is flattened adapter-side onto an {@code amount_kind}
 * discriminator plus a nullable {@code amount_value} column (the type carries no {@code kind()}
 * accessor, so the DBO switches over the permits). A {@code Quantity(0)} stores {@code amount_value = 0}
 * (non-null) while a {@code None} stores {@code amount_value = null} — the discriminator, not the
 * nullness, tells them apart, so the two never collapse. Both uuid references travel as text with a
 * {@code ::uuid} cast; the {@code lab_analysis_id} soft reference is a plain column (no FK).
 * <p>
 * The logical {@code (input_name, lab_analysis_id)} composite UNIQUE is DDL-only — not declared on
 * {@code @DboSchema}.
 */
@DboSchema(table = "reported_recommendation", primaryKey = "id", entity = ReportedRecommendation.class)
final class ReportedRecommendationDbo implements Dbo {
    String id;
    String inputName;
    String labAnalysisId;
    String amountKind;
    BigDecimal amountValue;   // Quantity.value (incl. 0) or BelowDetectionLimit.limit; null for NONE
    String unit;
    String route;             // nullable

    private static final Observer observer = Observer.forClass(ReportedRecommendationDbo.class);

    static ReportedRecommendationDbo from(ReportedRecommendation recommendation) {
        observer.arguments("from", i -> i
                .namedEntity(recommendation, "recommendation"))
                .throwWhenInvalid();
        ReportedRecommendationDbo d = new ReportedRecommendationDbo();
        d.id = NamedValues.value(recommendation.id()).toString();
        d.inputName = NamedValues.value(recommendation.inputName());
        d.labAnalysisId = NamedValues.value(recommendation.labAnalysisId()).toString();
        switch (recommendation.amount()) {
            case RecommendedAmount.Quantity q -> {
                d.amountKind = "QUANTITY";
                d.amountValue = q.value();
            }
            case RecommendedAmount.None n -> d.amountKind = "NONE";
            case RecommendedAmount.BelowDetectionLimit b -> {
                d.amountKind = "BELOW_DETECTION_LIMIT";
                d.amountValue = b.limit();
            }
        }
        d.unit = recommendation.unit().name();
        d.route = recommendation.route() == null ? null : recommendation.route().name();
        return d;
    }

    ReportedRecommendation toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ReportedRecommendation(
                NamedValues.read(ReportedRecommendationId.class, id),
                RecommendedInputName.of(inputName),
                NamedValues.read(LabAnalysisId.class, labAnalysisId),
                amount(),
                Enums.named(MeasurementUnit.class, unit),
                Enums.named(ReportedRecommendation.ApplicationRoute.class, route));
    }

    /**
     * The amount in the kind {@code amountKind} names, or null when it names none: the recommendation is handed on
     * without an amount for its consumer to observe.
     */
    private RecommendedAmount amount() {
        if (!isAmountKind(amountKind)) {
            return null;
        }
        return switch (amountKind) {
            case "QUANTITY" -> new RecommendedAmount.Quantity(amountValue);
            case "NONE" -> new RecommendedAmount.None();
            default -> new RecommendedAmount.BelowDetectionLimit(amountValue);
        };
    }

    /** Whether {@code value} names one of the three amount kinds; null does not. */
    private static boolean isAmountKind(String value) {
        return "QUANTITY".equals(value) || "NONE".equals(value) || "BELOW_DETECTION_LIMIT".equals(value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .kebabFormat(inputName, "inputName")
                .maxLength(inputName, 48, "inputName")
                .notBlank(labAnalysisId, "labAnalysisId")
                .notBlank(amountKind, "amountKind")
                .maxLength(amountKind, 24, "amountKind")
                .isTrue(isAmountKind(amountKind), "isAmountKind")
                .notBlank(unit, "unit")
                .maxLength(unit, 24, "unit")
                .enumValue(unit, MeasurementUnit.class, "unit")
                .maxLength(route, 8, "route")
                .enumValue(route, ReportedRecommendation.ApplicationRoute.class, "route")
                .isTrue(NamedValues.read(ReportedRecommendationId.class, id) != null, "idIsUuid")
                .isTrue(NamedValues.read(LabAnalysisId.class, labAnalysisId) != null, "labAnalysisIdIsUuid");
    }
}
