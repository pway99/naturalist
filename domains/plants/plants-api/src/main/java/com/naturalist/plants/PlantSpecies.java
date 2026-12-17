package com.naturalist.plants;

import com.naturalist.biogeography.Bioregion;
import org.jspecify.annotations.Nullable;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicSpecies;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A plant species established or cultivated in the garden.
 * <p>
 * The garden's plant catalog covers three categories: permanent structural
 * plantings (California Pipevine, scented geranium hedge, fruit trees);
 * cover crop and habitat species (clover carpet, alyssum, dill, borage);
 * and food crops (tomatoes, Passiflora edulis). Each plant carries the full
 * Durrell four-level {@link Description}, making the catalog a living educational
 * resource as well as a management reference.
 * <p>
 * Ecological and horticultural function — what the plant <em>does</em> in the garden —
 * lives on {@link PlantEcologicalRole}, keyed by {@link PlantRankName} so a genus-rank
 * taxon can carry it too. {@link GrowthHabit} (structure) and {@link LifeCycle}
 * (duration) stay here: they are morphological traits of the taxon, not site-specific
 * assignments, and together they govern management cadence — annual replanting vs.
 * perennial maintenance vs. tree pruning. They are two orthogonal axes (a vine may be
 * annual or perennial), which is why the old single {@code PlantLifeForm} was split.
 * <p>
 * {@code nativeBioregions} records the {@link Bioregion}s where this species
 * is native. The set is informational at the species level and informs management
 * decisions: plants native to a bioregion the application is operating in are
 * generally exempt from invasive plant concerns and have evolved alongside the
 * local pollinator and butterfly communities. California Pipevine is the
 * clearest example — Pipevine Swallowtail co-evolved with Aristolochia
 * californica specifically. An empty set means we do not assert this species
 * is native to any of the recognised bioregions; it is not a claim of unknown.
 * <p>
 * Operational management — non-negotiable constraints, schedules, observation
 * cadence — lives on {@link com.naturalist.plants.management.PlantProgram}
 * records keyed off this plant's {@link PlantSpeciesName}. A plant may carry many
 * programs (e.g. pesticide-exclusion plus larval-monitoring); the botanical
 * record is intentionally free of operational fields.
 * <p>
 * {@code commonNames} carries vernacular labels (English first, other locales
 * as authored) under which a young naturalist might find this plant. The catalog
 * search index harvests these as additional surface forms; an empty set means
 * <em>no asserted common name yet</em>, not <em>none exist</em>.
 */
public record PlantSpecies(
        PlantSpeciesName name,
        PlantGenusName genusName,
        TaxonomicSpecies epithet,
        Description description,
        GrowthHabit growthHabit,
        LifeCycle lifeCycle,
        Set<Bioregion> nativeBioregions,
        Set<CommonName> commonNames,
        @Nullable EolPageId eolPage
) implements NamedEntity<PlantSpeciesName> {

    /** The longest epithet the store holds (the {@code plant_species.epithet} column). */
    public static final Integer MAX_EPITHET_LENGTH = 128;

    private static final Observer observer = Observer.forClass(PlantSpecies.class);

    public PlantSpecies withDescription(Description value) {
        return new PlantSpecies(name, genusName, epithet, value, growthHabit, lifeCycle, nativeBioregions, commonNames, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public PlantSpecies withEolPage(@Nullable EolPageId value) {
        return new PlantSpecies(name, genusName, epithet, description, growthHabit, lifeCycle, nativeBioregions, commonNames, value);
    }

    /**
     * Whether this species is recorded as native to the given bioregion.
     */
    public boolean isNativeTo(Bioregion bioregion) {
        observer.arguments("isNativeTo", i -> i.notNull(bioregion, "bioregion")).throwWhenInvalid();
        return nativeBioregions.contains(bioregion);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityName(genusName, "genusName")
                .namedValue(epithet, "epithet")
                .maxLength(epithet, TaxonomicSpecies::value, MAX_EPITHET_LENGTH, "epithet")
                .valueObject(description, "description")
                .notNull(growthHabit, "growthHabit")
                .notNull(lifeCycle, "lifeCycle")
                .notNull(nativeBioregions, "nativeBioregions")
                .noNullElements(nativeBioregions, "nativeBioregionsKnown")
                .valueObjectCollection(commonNames, "commonNames");
    }
}
