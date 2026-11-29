package com.naturalist.insects;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.habitat.VerticalLayer;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of an {@link InsectSpeciesInfo}'s {@code HabitatProfile.layers}
 * {@code @Nullable Set<VerticalLayer>}. Stored reference is the numeric {@code species_id}
 * (FK-enforced); the DBO carries the species's {@code name} for the mapper's JOIN projection (read)
 * and nested-select (write). {@link VerticalLayer} round-trips as its {@code name()} /
 * {@code valueOf}. Zero layer rows reconstruct as a {@code null} {@code layers} set (not-yet-
 * characterised), distinct from the required non-empty {@code zones}.
 */
@DboSchema(table = "insect_species_habitat_layer", primaryKey = "species_id,layer",
        foreignKeys = @Fk(columns = "species_id", references = "insect_species(id)"),
        entity = InsectSpeciesInfo.class)
final class InsectSpeciesHabitatLayerDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String layer;

    private static final Observer observer = Observer.forClass(InsectSpeciesHabitatLayerDbo.class);

    static InsectSpeciesHabitatLayerDbo from(InsectSpeciesName speciesName, VerticalLayer layer) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .notNull(layer, "layer"))
                .throwWhenInvalid();
        InsectSpeciesHabitatLayerDbo d = new InsectSpeciesHabitatLayerDbo();
        d.speciesName = NamedValues.value(speciesName);
        d.layer = layer.name();
        return d;
    }

    VerticalLayer toLayer() {
        observer.state("toLayer", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(VerticalLayer.class, layer);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(speciesName, "speciesName")
                .notBlank(layer, "layer")
                .maxLength(layer, 24, "layer")
                .enumValue(layer, VerticalLayer.class, "layer");
    }
}
