package com.naturalist.soil.observation;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The primary (macro) nutrient readings assembled for one analysis — the FGL "Primary Nutrients"
 * section: nitrate-nitrogen, phosphorus (as P₂O₅), and potassium (as K₂O) in both its exchangeable
 * and soluble fractions. A {@link ReadModel} (it composes {@link NutrientReading} entities).
 * <p>
 * Every slot is {@link Optional}. The section names the FGL <em>tomato</em> panel's rows, and a
 * panel run for another crop need not report all of them — an empty slot means the lab did not
 * report that nutrient. <b>Absent is not zero</b>, and consumers must render the two differently.
 * A null slot is a caller's slip, not a third state: the invariants count it.
 */
public record PrimaryNutrients(
        Optional<NutrientReading> nitrateN,
        Optional<NutrientReading> phosphorusP2O5,
        Optional<NutrientReading> potassiumExch,
        Optional<NutrientReading> potassiumSoluble
) implements ReadModel {

    /** The readings this section actually carries, in printed order. Absent slots are skipped. */
    public Stream<NutrientReading> present() {
        return Stream.of(nitrateN, phosphorusP2O5, potassiumExch, potassiumSoluble).flatMap(Optional::stream);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(nitrateN, "nitrateN")
                .whenNotNull(nitrateN, c -> c.namedEntityOrNull(nitrateN.orElse(null), "nitrateN"))
                .notNull(phosphorusP2O5, "phosphorusP2O5")
                .whenNotNull(phosphorusP2O5, c -> c.namedEntityOrNull(phosphorusP2O5.orElse(null), "phosphorusP2O5"))
                .notNull(potassiumExch, "potassiumExch")
                .whenNotNull(potassiumExch, c -> c.namedEntityOrNull(potassiumExch.orElse(null), "potassiumExch"))
                .notNull(potassiumSoluble, "potassiumSoluble")
                .whenNotNull(potassiumSoluble, c -> c.namedEntityOrNull(potassiumSoluble.orElse(null), "potassiumSoluble"));
    }
}
