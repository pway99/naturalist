package com.naturalist.plants;

import com.naturalist.biogeography.Bioregion;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of a {@link PlantSpecies}'s {@code Set<Bioregion>}. Stored reference is
 * the numeric {@code species_id} (FK-enforced); the DBO carries the species's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write). {@link Bioregion} is a
 * {@code kernels/biogeography} sealed vocabulary persisted as its {@code slug()} — no FK on the
 * slug column; an unknown slug maps to null at reconstruction ({@link Bioregion#find(String)}).
 */
@DboSchema(table = "plant_species_native_bioregion", primaryKey = "species_id,bioregion",
        foreignKeys = @Fk(columns = "species_id", references = "plant_species(id)"),
        entity = PlantSpecies.class)
final class PlantSpeciesNativeBioregionDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String bioregion;    // biogeography slug (no FK)

    private static final Observer observer = Observer.forClass(PlantSpeciesNativeBioregionDbo.class);

    static PlantSpeciesNativeBioregionDbo from(PlantSpeciesName speciesName, Bioregion bioregion) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .notNull(bioregion, "bioregion"))
                .throwWhenInvalid();
        PlantSpeciesNativeBioregionDbo d = new PlantSpeciesNativeBioregionDbo();
        d.speciesName = NamedValues.value(speciesName);
        d.bioregion = bioregion.slug();
        return d;
    }

    Bioregion toBioregion() {
        observer.state("toBioregion", s -> s.observable(this, "row")).observe(Level.WARN);
        return Bioregion.find(bioregion).orElse(null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(speciesName, "speciesName")
                .notBlank(bioregion, "bioregion")
                .maxLength(bioregion, 64, "bioregion")
                .isTrue(Bioregion.find(bioregion).isPresent(), "isBioregion");
    }
}
