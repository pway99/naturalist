package com.naturalist.soil.observation;

import com.naturalist.measurements.ElectricalConductivity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.soil.SoilPH;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link SoilPhysicalCharacteristics} — a surrogate-UUID {@code Entity},
 * one row per analysis. Both uuid references travel as text with a {@code ::uuid} cast; the
 * {@code lab_analysis_id} soft reference is a plain column (no FK). Every measurement value type
 * flattens onto an unconstrained {@code NUMERIC} column via {@code .value()} and rebuilds via its
 * {@code of(BigDecimal)} factory, round-tripping at its exact scale. The owned
 * {@link CationBaseSaturation} value object flattens onto the six {@code cbs_*} columns plus the
 * boolean detection-limit flag.
 * <p>
 * The single-column {@code lab_analysis_id} UNIQUE (the 1:1 grain) is enforced by DDL only — it is
 * not declared on {@code @DboSchema}.
 */
@DboSchema(table = "soil_physical_characteristics", primaryKey = "id", entity = SoilPhysicalCharacteristics.class)
final class SoilPhysicalCharacteristicsDbo implements Dbo {
    String id;
    String labAnalysisId;
    BigDecimal cecMeqPer100g;
    BigDecimal ph;
    BigDecimal ecDsPerMeter;
    BigDecimal sar;
    BigDecimal limestonePct;
    BigDecimal saturationPct;
    // CationBaseSaturation
    BigDecimal cbsCalciumPct;
    BigDecimal cbsMagnesiumPct;
    BigDecimal cbsPotassiumPct;
    BigDecimal cbsSodiumPct;
    BigDecimal cbsHydrogenPct;
    Boolean cbsHydrogenBelowDetectionLimit;

    private static final Observer observer = Observer.forClass(SoilPhysicalCharacteristicsDbo.class);

    static SoilPhysicalCharacteristicsDbo from(SoilPhysicalCharacteristics characteristics) {
        observer.arguments("from", i -> i
                .namedEntity(characteristics, "characteristics"))
                .throwWhenInvalid();
        SoilPhysicalCharacteristicsDbo d = new SoilPhysicalCharacteristicsDbo();
        d.id = NamedValues.value(characteristics.id()).toString();
        d.labAnalysisId = NamedValues.value(characteristics.labAnalysisId()).toString();
        d.cecMeqPer100g = NamedValues.value(characteristics.cecMeqPer100g());
        d.ph = NamedValues.value(characteristics.pH());
        d.ecDsPerMeter = NamedValues.value(characteristics.ecDsPerMeter());
        d.sar = NamedValues.value(characteristics.sar());
        d.limestonePct = NamedValues.value(characteristics.limestonePct());
        d.saturationPct = NamedValues.value(characteristics.saturationPct());
        CationBaseSaturation cbs = characteristics.cationBaseSaturation();
        d.cbsCalciumPct = cbs.calciumPct();
        d.cbsMagnesiumPct = cbs.magnesiumPct();
        d.cbsPotassiumPct = cbs.potassiumPct();
        d.cbsSodiumPct = cbs.sodiumPct();
        d.cbsHydrogenPct = cbs.hydrogenPct();
        d.cbsHydrogenBelowDetectionLimit = cbs.hydrogenBelowDetectionLimit();
        return d;
    }

    SoilPhysicalCharacteristics toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new SoilPhysicalCharacteristics(
                NamedValues.read(SoilPhysicalCharacteristicsId.class, id),
                NamedValues.read(LabAnalysisId.class, labAnalysisId),
                CecMeqPer100g.of(cecMeqPer100g),
                SoilPH.of(ph),
                ElectricalConductivity.of(ecDsPerMeter),
                SodiumAdsorptionRatio.of(sar),
                LimestonePct.of(limestonePct),
                SaturationPct.of(saturationPct),
                new CationBaseSaturation(
                        cbsCalciumPct, cbsMagnesiumPct, cbsPotassiumPct,
                        cbsSodiumPct, cbsHydrogenPct, cbsHydrogenBelowDetectionLimit));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(labAnalysisId, "labAnalysisId")
                .notNull(cecMeqPer100g, "cecMeqPer100g")
                .notNull(ph, "ph")
                .notNull(ecDsPerMeter, "ecDsPerMeter")
                .notNull(sar, "sar")
                .notNull(limestonePct, "limestonePct")
                .notNull(saturationPct, "saturationPct")
                .notNull(cbsCalciumPct, "cbsCalciumPct")
                .notNull(cbsMagnesiumPct, "cbsMagnesiumPct")
                .notNull(cbsPotassiumPct, "cbsPotassiumPct")
                .notNull(cbsSodiumPct, "cbsSodiumPct")
                .notNull(cbsHydrogenPct, "cbsHydrogenPct")
                .notNull(cbsHydrogenBelowDetectionLimit, "cbsHydrogenBelowDetectionLimit")
                .isTrue(NamedValues.read(SoilPhysicalCharacteristicsId.class, id) != null, "idIsUuid")
                .isTrue(NamedValues.read(LabAnalysisId.class, labAnalysisId) != null, "labAnalysisIdIsUuid");
    }
}
