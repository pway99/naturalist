package com.naturalist.arachnids;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued arachnid species — the leaf of the arachnid Linnaean chain, under
 * {@link ArachnidGenus}.
 * <p>
 * Arachnida covers spiders (Araneae), harvestmen (Opiliones), mites (Acari) and
 * pseudoscorpions (Pseudoscorpiones); the order is reached by walking up through the genus
 * and family, not carried here. All garden arachnids are predators, and their ecological
 * service is invertebrate pest suppression rather than the pollinator or decomposer roles
 * insects fill.
 * <p>
 * {@code huntingStrategy} is <b>optional</b> at the species rung: the strategy normally
 * belongs to the family ({@link ArachnidFamily#huntingStrategy()}), and a species states
 * its own only where it departs from it. {@code ArachnidQuery.huntingStrategyOf} answers
 * the effective strategy — the species' own, else its family's. {@code sightingNotes}
 * captures garden field observations and is {@link Nullable}.
 * <p>
 * {@code commonNames} carries vernacular labels; an empty set means <em>no asserted common
 * name yet</em>, not <em>none exist</em>.
 */
public record ArachnidSpecies(
        ArachnidSpeciesName name,
        ArachnidGenusName genusName,
        TaxonomicSpecies epithet,
        Description description,
        Set<CommonName> commonNames,
        @Nullable HuntingStrategy huntingStrategy,
        @Nullable String sightingNotes
) implements NamedEntity<ArachnidSpeciesName> {

    /** The longest epithet the store holds (the {@code arachnid_species.epithet} column). */
    public static final Integer MAX_EPITHET_LENGTH = 128;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityName(genusName, "genusName")
                .namedValue(epithet, "epithet")
                .maxLength(epithet, TaxonomicSpecies::value, MAX_EPITHET_LENGTH, "epithet")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames");
    }
}
