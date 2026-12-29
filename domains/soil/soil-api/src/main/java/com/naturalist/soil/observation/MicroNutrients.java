package com.naturalist.soil.observation;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The micronutrient readings assembled for one analysis — the FGL "Micro Nutrients" section: zinc,
 * manganese, iron, copper, boron, and chloride. A {@link ReadModel} (it composes
 * {@link NutrientReading} entities).
 * <p>
 * Every slot is {@link Optional}; an empty slot means the lab did not report that nutrient, which
 * is not the same as reporting zero. See {@link NutrientPanel}. Micros are the likeliest
 * section to come back short — labs vary most in which trace elements they run.
 */
public record MicroNutrients(
        Optional<NutrientReading> zinc,
        Optional<NutrientReading> manganese,
        Optional<NutrientReading> iron,
        Optional<NutrientReading> copper,
        Optional<NutrientReading> boron,
        Optional<NutrientReading> chloride
) implements ReadModel {

    /** The readings this section actually carries, in printed order. Absent slots are skipped. */
    public Stream<NutrientReading> present() {
        return Stream.of(zinc, manganese, iron, copper, boron, chloride).flatMap(Optional::stream);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(zinc, "zinc")
                .whenNotNull(zinc, c -> c.namedEntityOrNull(zinc.orElse(null), "zinc"))
                .notNull(manganese, "manganese")
                .whenNotNull(manganese, c -> c.namedEntityOrNull(manganese.orElse(null), "manganese"))
                .notNull(iron, "iron")
                .whenNotNull(iron, c -> c.namedEntityOrNull(iron.orElse(null), "iron"))
                .notNull(copper, "copper")
                .whenNotNull(copper, c -> c.namedEntityOrNull(copper.orElse(null), "copper"))
                .notNull(boron, "boron")
                .whenNotNull(boron, c -> c.namedEntityOrNull(boron.orElse(null), "boron"))
                .notNull(chloride, "chloride")
                .whenNotNull(chloride, c -> c.namedEntityOrNull(chloride.orElse(null), "chloride"));
    }
}
