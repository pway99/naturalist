package com.naturalist.soil.observation;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class NutrientLineTest {

    private static final ReportedOptimum OPTIMUM = new ReportedOptimum(ReportedOptimumId.create(), Nutrients.NITRATE_N,
            LabAnalysisId.create(), new OptimumRange.Closed(new BigDecimal("5.3"), new BigDecimal("7.2")), MeasurementUnit.values()[0]);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static NutrientReading reading(NutrientReadingId id, String value) {
        return new NutrientReading(id, Nutrients.NITRATE_N, OPTIMUM.labAnalysisId(), new BigDecimal(value), OPTIMUM.unit());
    }

    @Test
    void of_aReadingWithABadValue_keepsItOnTheLine_countedAndNotCompared() {
        Optional<NutrientReading> negative = Optional.of(reading(NutrientReadingId.create(), "-1"));

        NutrientLine line = NutrientLine.of(Nutrients.NITRATE_N, negative, Optional.of(OPTIMUM));

        assertThat(line.reading()).isEqualTo(negative);
        assertThat(line.comparison()).isEqualTo(OptimumComparison.notComparable());
        assertThat(counts.violations("NutrientLine.of.reading.value")).hasSize(1);
    }

    @Test
    void of_aReadingWrongElsewhere_isStillCompared() {
        NutrientLine line = NutrientLine.of(Nutrients.NITRATE_N, Optional.of(reading(null, "6.0")), Optional.of(OPTIMUM));

        assertThat(line.comparison().verdict()).isEqualTo(OptimumComparison.Verdict.WITHIN);
    }

    @Test
    void comparison_ofABadValueOrRange_isCountedAndNotComparable() {
        ReportedOptimum rangeless = new ReportedOptimum(OPTIMUM.id(), OPTIMUM.nutrientName(), OPTIMUM.labAnalysisId(), null,
                OPTIMUM.unit());
        NutrientReading sound = reading(NutrientReadingId.create(), "6.0");

        assertThat(OptimumComparison.of(Optional.of(reading(NutrientReadingId.create(), "-1")), Optional.of(OPTIMUM)))
                .isEqualTo(OptimumComparison.notComparable());
        assertThat(OptimumComparison.of(Optional.of(sound), Optional.of(rangeless)))
                .isEqualTo(OptimumComparison.notComparable());
        assertThat(counts.violations("OptimumComparison.of.reading.value")).hasSize(1);
        assertThat(counts.violationsUnder("OptimumComparison.of.optimum.range")).isNotEmpty();
    }
}
