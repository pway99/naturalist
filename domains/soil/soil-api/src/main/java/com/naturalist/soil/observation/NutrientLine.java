package com.naturalist.soil.observation;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Optional;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/**
 * One row of a lab report as a reader should see it: the nutrient, what was measured, what the lab
 * printed as optimum, and how the two compare. A presentation projection — it introduces no facts,
 * it only puts already-stored ones on the same line.
 * <p>
 * <b>Why this exists rather than template logic.</b> The rules that keep this page honest —
 * absent is not zero, no band positions, every assessment attributed — are domain rules, and a
 * template is the worst place to keep them. Each is enforced here by construction: the reading and
 * the optimum are {@link Optional}, the comparison is a three-way position that carries its
 * {@link AssessmentSource}, and there is nowhere to put a band. A template rendering a
 * {@code NutrientLine} cannot break the rules by omission.
 * <p>
 * Both {@code reading} and {@code optimum} are independently optional, and all four combinations
 * are real: a lab may report a value with no optimum, an optimum with no value (a row it ran no
 * test for), both, or neither.
 */
public record NutrientLine(
        NutrientName nutrientName,
        Optional<NutrientReading> reading,
        Optional<ReportedOptimum> optimum,
        OptimumComparison comparison
) implements ReadModel {

    private static final Observer observer = Observer.forClass(NutrientLine.class);

    public NutrientLine {
        // lenient: a missing verdict carries on as not comparable, counted so the caller that passed it can be found
        OptimumComparison comparisonGiven = comparison;
        comparison = observer.arguments("constructor", i -> i
                .notNull(comparisonGiven, "comparison"))
                .observe(Level.WARN)
                .whenValid(() -> comparisonGiven)
                .otherwise(OptimumComparison::notComparable);
        reading = reading == null ? Optional.empty() : reading;
        optimum = optimum == null ? Optional.empty() : optimum;
    }

    /** Pairs a nutrient's measurement with its printed optimum and compares them. */
    public static NutrientLine of(NutrientName nutrientName,
                                  Optional<NutrientReading> reading,
                                  Optional<ReportedOptimum> optimum) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .entityName(nutrientName, "nutrientName")
                .notNull(reading, "reading")
                .notNull(optimum, "optimum"))
                .throwWhenInvalid();
        // the line keeps a reading or an optimum that breaks its rules, for its consumer to judge, and compares nothing
        OptimumComparison comparison = methodObserver.arguments(i -> i
                .namedEntityOrNull(reading.orElse(null), "reading", only(NutrientReading::value))
                .namedEntityOrNull(optimum.orElse(null), "optimum", only(ReportedOptimum::range)))
                .observe(Level.WARN)
                .whenValid(() -> OptimumComparison.of(reading, optimum))
                .otherwise(OptimumComparison::notComparable);
        return new NutrientLine(nutrientName, reading, optimum, comparison);
    }

    /** Whether the lab reported a value for this nutrient at all. */
    public boolean wasMeasured() {
        return reading.isPresent();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(nutrientName, "nutrientName")
                .valueObject(comparison, "comparison")
                .namedEntityOrNull(reading.orElse(null), "reading")
                .namedEntityOrNull(optimum.orElse(null), "optimum");
    }
}
