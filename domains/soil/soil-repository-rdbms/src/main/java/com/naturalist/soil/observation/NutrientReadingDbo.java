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
 * Flat persistence view of {@link NutrientReading} — a surrogate-UUID {@code Entity}, one reading
 * per nutrient per analysis. Both the {@code id} and the soft {@code labAnalysisId} reference travel
 * as text with a {@code ::uuid} cast (no FK, no JOIN — the analysis is a soft reference). The
 * {@code nutrientName} slug and the {@code MeasurementUnit} enum are plain columns; {@code value} is
 * an unconstrained {@code NUMERIC} that round-trips at its exact {@code BigDecimal} scale.
 * <p>
 * The logical {@code (nutrient_name, lab_analysis_id)} composite UNIQUE is enforced by DDL only —
 * it is not declared on {@code @DboSchema} (the validator checks single-column uniques).
 */
@DboSchema(table = "nutrient_reading", primaryKey = "id", entity = NutrientReading.class)
final class NutrientReadingDbo implements Dbo {
    String id;
    String nutrientName;
    String labAnalysisId;
    BigDecimal value;
    String unit;

    private static final Observer observer = Observer.forClass(NutrientReadingDbo.class);

    static NutrientReadingDbo from(NutrientReading reading) {
        observer.arguments("from", i -> i
                .namedEntity(reading, "reading"))
                .throwWhenInvalid();
        NutrientReadingDbo d = new NutrientReadingDbo();
        d.id = NamedValues.value(reading.id()).toString();
        d.nutrientName = NamedValues.value(reading.nutrientName());
        d.labAnalysisId = NamedValues.value(reading.labAnalysisId()).toString();
        d.value = reading.value();
        d.unit = reading.unit().name();
        return d;
    }

    NutrientReading toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new NutrientReading(
                NamedValues.read(NutrientReadingId.class, id),
                NutrientName.of(nutrientName),
                NamedValues.read(LabAnalysisId.class, labAnalysisId),
                value,
                Enums.named(MeasurementUnit.class, unit));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .kebabFormat(nutrientName, "nutrientName")
                .maxLength(nutrientName, 48, "nutrientName")
                .notBlank(labAnalysisId, "labAnalysisId")
                .notNull(value, "value")
                .notBlank(unit, "unit")
                .maxLength(unit, 24, "unit")
                .enumValue(unit, MeasurementUnit.class, "unit")
                .isTrue(NamedValues.read(NutrientReadingId.class, id) != null, "idIsUuid")
                .isTrue(NamedValues.read(LabAnalysisId.class, labAnalysisId) != null, "labAnalysisIdIsUuid");
    }
}
