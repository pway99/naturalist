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
 * Flat persistence view of {@link ReportedOptimum} — a surrogate-UUID {@code Entity}. The sealed
 * {@link OptimumRange} value object is flattened adapter-side onto a {@code range_shape} discriminator
 * plus nullable {@code range_min}/{@code range_max} columns (the type carries no {@code kind()}
 * accessor, so the DBO switches over the permits). Both uuid references travel as text with a
 * {@code ::uuid} cast; the {@code lab_analysis_id} soft reference is a plain column (no FK).
 * <p>
 * The logical {@code (nutrient_name, lab_analysis_id)} composite UNIQUE is DDL-only — not declared
 * on {@code @DboSchema}.
 */
@DboSchema(table = "reported_optimum", primaryKey = "id", entity = ReportedOptimum.class)
final class ReportedOptimumDbo implements Dbo {
    String id;
    String nutrientName;
    String labAnalysisId;
    String rangeShape;
    BigDecimal rangeMin;   // set for CLOSED, LOWER_BOUNDED
    BigDecimal rangeMax;   // set for CLOSED, UPPER_BOUNDED
    String unit;

    private static final Observer observer = Observer.forClass(ReportedOptimumDbo.class);

    static ReportedOptimumDbo from(ReportedOptimum optimum) {
        observer.arguments("from", i -> i
                .namedEntity(optimum, "optimum"))
                .throwWhenInvalid();
        ReportedOptimumDbo d = new ReportedOptimumDbo();
        d.id = NamedValues.value(optimum.id()).toString();
        d.nutrientName = NamedValues.value(optimum.nutrientName());
        d.labAnalysisId = NamedValues.value(optimum.labAnalysisId()).toString();
        switch (optimum.range()) {
            case OptimumRange.Closed c -> {
                d.rangeShape = "CLOSED";
                d.rangeMin = c.min();
                d.rangeMax = c.max();
            }
            case OptimumRange.UpperBounded u -> {
                d.rangeShape = "UPPER_BOUNDED";
                d.rangeMax = u.max();
            }
            case OptimumRange.LowerBounded l -> {
                d.rangeShape = "LOWER_BOUNDED";
                d.rangeMin = l.min();
            }
            case OptimumRange.NotApplicable n -> d.rangeShape = "NOT_APPLICABLE";
        }
        d.unit = optimum.unit().name();
        return d;
    }

    ReportedOptimum toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ReportedOptimum(
                NamedValues.read(ReportedOptimumId.class, id),
                NutrientName.of(nutrientName),
                NamedValues.read(LabAnalysisId.class, labAnalysisId),
                range(),
                Enums.named(MeasurementUnit.class, unit));
    }

    /**
     * The range in the shape {@code rangeShape} names, or null when it names none: the optimum is handed on
     * without a range for its consumer to observe.
     */
    private OptimumRange range() {
        if (!isRangeShape(rangeShape)) {
            return null;
        }
        return switch (rangeShape) {
            case "CLOSED" -> new OptimumRange.Closed(rangeMin, rangeMax);
            case "UPPER_BOUNDED" -> new OptimumRange.UpperBounded(rangeMax);
            case "LOWER_BOUNDED" -> new OptimumRange.LowerBounded(rangeMin);
            default -> new OptimumRange.NotApplicable();
        };
    }

    /** Whether {@code value} names one of the four range shapes; null does not. */
    private static boolean isRangeShape(String value) {
        return "CLOSED".equals(value) || "UPPER_BOUNDED".equals(value)
                || "LOWER_BOUNDED".equals(value) || "NOT_APPLICABLE".equals(value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .kebabFormat(nutrientName, "nutrientName")
                .maxLength(nutrientName, 48, "nutrientName")
                .notBlank(labAnalysisId, "labAnalysisId")
                .notBlank(rangeShape, "rangeShape")
                .maxLength(rangeShape, 16, "rangeShape")
                .isTrue(isRangeShape(rangeShape), "isRangeShape")
                .notBlank(unit, "unit")
                .maxLength(unit, 24, "unit")
                .enumValue(unit, MeasurementUnit.class, "unit")
                .isTrue(NamedValues.read(ReportedOptimumId.class, id) != null, "idIsUuid")
                .isTrue(NamedValues.read(LabAnalysisId.class, labAnalysisId) != null, "labAnalysisIdIsUuid");
    }
}
