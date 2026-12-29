package com.naturalist.soil.observation;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The secondary nutrient readings assembled for one analysis — the FGL "Secondary Nutrients"
 * section: calcium, magnesium, and sodium in both exchangeable and soluble fractions, plus sulfate.
 * A {@link ReadModel} (it composes {@link NutrientReading} entities).
 * <p>
 * Every slot is {@link Optional}; an empty slot means the lab did not report that nutrient, which
 * is not the same as reporting zero. See {@link NutrientPanel}.
 */
public record SecondaryNutrients(
        Optional<NutrientReading> calciumExch,
        Optional<NutrientReading> calciumSoluble,
        Optional<NutrientReading> magnesiumExch,
        Optional<NutrientReading> magnesiumSoluble,
        Optional<NutrientReading> sodiumExch,
        Optional<NutrientReading> sodiumSoluble,
        Optional<NutrientReading> sulfate
) implements ReadModel {

    /** The readings this section actually carries, in printed order. Absent slots are skipped. */
    public Stream<NutrientReading> present() {
        return Stream.of(calciumExch, calciumSoluble, magnesiumExch, magnesiumSoluble,
                sodiumExch, sodiumSoluble, sulfate).flatMap(Optional::stream);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(calciumExch, "calciumExch")
                .whenNotNull(calciumExch, c -> c.namedEntityOrNull(calciumExch.orElse(null), "calciumExch"))
                .notNull(calciumSoluble, "calciumSoluble")
                .whenNotNull(calciumSoluble, c -> c.namedEntityOrNull(calciumSoluble.orElse(null), "calciumSoluble"))
                .notNull(magnesiumExch, "magnesiumExch")
                .whenNotNull(magnesiumExch, c -> c.namedEntityOrNull(magnesiumExch.orElse(null), "magnesiumExch"))
                .notNull(magnesiumSoluble, "magnesiumSoluble")
                .whenNotNull(magnesiumSoluble, c -> c.namedEntityOrNull(magnesiumSoluble.orElse(null), "magnesiumSoluble"))
                .notNull(sodiumExch, "sodiumExch")
                .whenNotNull(sodiumExch, c -> c.namedEntityOrNull(sodiumExch.orElse(null), "sodiumExch"))
                .notNull(sodiumSoluble, "sodiumSoluble")
                .whenNotNull(sodiumSoluble, c -> c.namedEntityOrNull(sodiumSoluble.orElse(null), "sodiumSoluble"))
                .notNull(sulfate, "sulfate")
                .whenNotNull(sulfate, c -> c.namedEntityOrNull(sulfate.orElse(null), "sulfate"));
    }
}
