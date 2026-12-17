package com.naturalist.arachnids;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanFamily;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued arachnid family — the rank between {@link ArachnidOrder} and
 * {@link ArachnidGenus} in the Linnaean hierarchy.
 * <p>
 * Family-rank records are first-class catalog citizens, not placeholders for unfinished
 * species identifications. A naturalist who recognises a crab spider (Thomisidae) without
 * resolving the genus has a permanent home for that observation here. As identification
 * firms, an {@code ArachnidGenus} record is added alongside this family record, and
 * eventually an {@link ArachnidSpecies} alongside that — the family record is never
 * replaced or migrated.
 * <p>
 * The family is where the {@link HuntingStrategy} lives, and it is <b>required</b> here:
 * how a spider makes its living is a trait of the family (orb weavers spin webs, crab
 * spiders ambush, wolf spiders pursue), so every family states it. A genus inherits its
 * family's strategy, and a species may override with its own (see
 * {@link ArachnidSpecies#huntingStrategy()}); {@code ArachnidQuery.huntingStrategyOf}
 * resolves the effective value.
 * <p>
 * {@code sightingNotes} captures garden field observations specific to the family, and
 * is {@link Nullable}: absent until someone has seen one and written it down.
 * {@code commonNames} carries vernacular labels; an empty set means <em>no asserted common
 * name yet</em>, not <em>none exist</em>.
 */
public record ArachnidFamily(
        ArachnidFamilyName name,
        ArachnidOrderName orderName,
        TaxonomicFamily family,
        Description description,
        Set<CommonName> commonNames,
        HuntingStrategy huntingStrategy,
        @Nullable String sightingNotes,
        @Nullable EolPageId eolPage
) implements NamedEntity<ArachnidFamilyName>, LinnaeanFamily<ArachnidOrderName> {

    /** The longest taxonomic family the store holds (the {@code arachnid_family.taxonomic_family} column). */
    public static final Integer MAX_FAMILY_LENGTH = 128;

    public ArachnidFamily withDescription(Description value) {
        return new ArachnidFamily(name, orderName, family, value, commonNames, huntingStrategy, sightingNotes, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public ArachnidFamily withEolPage(@Nullable EolPageId value) {
        return new ArachnidFamily(name, orderName, family, description, commonNames, huntingStrategy, sightingNotes, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityName(orderName, "orderName")
                .namedValue(family, "family")
                .maxLength(family, TaxonomicFamily::value, MAX_FAMILY_LENGTH, "family")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .notNull(huntingStrategy, "huntingStrategy");
    }
}
