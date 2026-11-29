package com.naturalist.insects;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.habitat.HabitatZone;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of an {@link InsectSpeciesInfo}'s {@code HabitatProfile.zones}
 * {@code Set<HabitatZone>}. Stored reference is the numeric {@code species_id} (FK-enforced); the DBO
 * carries the species's {@code name} for the mapper's JOIN projection (read) and nested-select
 * (write). {@link HabitatZone} round-trips as its {@code name()} / {@code valueOf}. The presence of
 * any zone row is what marks the whole {@code HabitatProfile} group present on read.
 */
@DboSchema(table = "insect_species_habitat_zone", primaryKey = "species_id,zone",
        foreignKeys = @Fk(columns = "species_id", references = "insect_species(id)"),
        entity = InsectSpeciesInfo.class)
final class InsectSpeciesHabitatZoneDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String zone;

    private static final Observer observer = Observer.forClass(InsectSpeciesHabitatZoneDbo.class);

    static InsectSpeciesHabitatZoneDbo from(InsectSpeciesName speciesName, HabitatZone zone) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .notNull(zone, "zone"))
                .throwWhenInvalid();
        InsectSpeciesHabitatZoneDbo d = new InsectSpeciesHabitatZoneDbo();
        d.speciesName = NamedValues.value(speciesName);
        d.zone = zone.name();
        return d;
    }

    HabitatZone toZone() {
        observer.state("toZone", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(HabitatZone.class, zone);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(speciesName, "speciesName")
                .notBlank(zone, "zone")
                .maxLength(zone, 24, "zone")
                .enumValue(zone, HabitatZone.class, "zone");
    }
}
