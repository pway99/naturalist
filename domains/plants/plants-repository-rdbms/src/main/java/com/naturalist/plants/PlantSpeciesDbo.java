package com.naturalist.plants;

import com.naturalist.biogeography.Bioregion;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.TaxonomicSpecies;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link PlantSpecies} rank record — the bottom of the plant Linnaean chain. The
 * upward reference to the parent {@link PlantGenus} is stored as {@code genus_id} (FK-enforced); the
 * DBO carries the genus's {@code name} in {@link #genusName} for the mapper's JOIN projection (read)
 * and nested-select (write). {@code growthHabit} and {@code lifeCycle} are enum names on
 * {@code varchar(32)} columns. The two multi-valued members become child tables:
 * {@link PlantSpeciesCommonNameDbo} and {@link PlantSpeciesNativeBioregionDbo}.
 */
@DboSchema(table = "plant_species", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "genus_id", references = "plant_genus(id)"),
        entity = PlantSpecies.class)
final class PlantSpeciesDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String genusName;     // JOIN projection (read) / nested-select key (write); stored as genus_id
    String epithet;
    String growthHabit;
    String lifeCycle;
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;
    String eolPageId;     // EOL page id, nullable (no FK)

    private static final Observer observer = Observer.forClass(PlantSpeciesDbo.class);

    static PlantSpeciesDbo from(PlantSpecies s) {
        observer.arguments("from", i -> i
                .namedEntity(s, "s"))
                .throwWhenInvalid();
        PlantSpeciesDbo d = new PlantSpeciesDbo();
        d.name = NamedValues.value(s.name());
        d.genusName = NamedValues.value(s.genusName());
        d.epithet = NamedValues.value(s.epithet());
        d.growthHabit = s.growthHabit().name();
        d.lifeCycle = s.lifeCycle().name();
        Description desc = s.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        d.eolPageId = s.eolPage() == null ? null : NamedValues.value(s.eolPage());
        return d;
    }

    PlantSpecies toEntity(Set<Bioregion> nativeBioregions, Set<CommonName> commonNames) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<Bioregion> nativeBioregionsOrNone = methodObserver.arguments(i -> i
                .notNull(nativeBioregions, "nativeBioregions"))
                .observe(Level.WARN)
                .whenValid(() -> nativeBioregions)
                .otherwise(Set::of);
        Set<CommonName> commonNamesOrNone = methodObserver.arguments(i -> i
                .notNull(commonNames, "commonNames"))
                .observe(Level.WARN)
                .whenValid(() -> commonNames)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new PlantSpecies(
                PlantSpeciesName.of(name),
                PlantGenusName.of(genusName),
                TaxonomicSpecies.of(epithet),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                Enums.named(GrowthHabit.class, growthHabit),
                Enums.named(LifeCycle.class, lifeCycle),
                nativeBioregionsOrNone,
                commonNamesOrNone, eolPageId == null ? null : EolPageId.of(eolPageId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(genusName, "genusName")
                .notBlank(epithet, "epithet")
                .maxLength(epithet, PlantSpecies.MAX_EPITHET_LENGTH, "epithet")
                .notBlank(growthHabit, "growthHabit")
                .maxLength(growthHabit, 32, "growthHabit")
                .enumValue(growthHabit, GrowthHabit.class, "growthHabit")
                .notBlank(lifeCycle, "lifeCycle")
                .maxLength(lifeCycle, 32, "lifeCycle")
                .enumValue(lifeCycle, LifeCycle.class, "lifeCycle")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity")
                .namedValueOrNull(eolPageId == null ? null : EolPageId.of(eolPageId), "eolPageId");
    }
}
