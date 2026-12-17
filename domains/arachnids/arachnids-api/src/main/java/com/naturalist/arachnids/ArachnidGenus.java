package com.naturalist.arachnids;

import com.naturalist.ddd.NamedEntity;
import org.jspecify.annotations.Nullable;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanGenus;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued arachnid genus — the rank between {@link ArachnidFamily} and
 * {@link ArachnidSpecies} in the Linnaean hierarchy.
 * <p>
 * Genus-rank records are first-class catalog citizens — a naturalist who recognises a
 * {@code Latrodectus} widow without resolving the species has a permanent home for that
 * observation here. As identification firms, an {@link ArachnidSpecies} record is added
 * alongside this genus record; the genus record is never replaced or migrated.
 * <p>
 * The {@link #familyName} component is the upward typed reference to the parent
 * {@link ArachnidFamily}. The redundant {@link #family} epithet is carried locally so a
 * catalog-assembly chain check (this genus's {@code family} epithet must equal its
 * resolved parent family's {@code family} epithet) does not require resolving the parent.
 * The order is deliberately <em>not</em> carried here: it is two rungs up, which is a copy
 * rather than a chain check. Resolve it through the parent family.
 * <p>
 * A genus carries no hunting strategy of its own; it takes its family's.
 */
public record ArachnidGenus(
        ArachnidGenusName name,
        ArachnidFamilyName familyName,
        TaxonomicFamily family,
        TaxonomicGenus genus,
        Description description,
        Set<CommonName> commonNames,
        @Nullable EolPageId eolPage
) implements NamedEntity<ArachnidGenusName>, LinnaeanGenus<ArachnidFamilyName> {

    /** The longest taxonomic family the store holds (the {@code arachnid_genus.taxonomic_family} column). */
    public static final Integer MAX_FAMILY_LENGTH = 128;

    /** The longest taxonomic genus the store holds (the {@code arachnid_genus.taxonomic_genus} column). */
    public static final Integer MAX_GENUS_LENGTH = 128;

    public ArachnidGenus withDescription(Description value) {
        return new ArachnidGenus(name, familyName, family, genus, value, commonNames, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public ArachnidGenus withEolPage(@Nullable EolPageId value) {
        return new ArachnidGenus(name, familyName, family, genus, description, commonNames, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValueOrNull(eolPage, "eolPage")
                .entityName(familyName, "familyName")
                .namedValue(family, "family")
                .maxLength(family, TaxonomicFamily::value, MAX_FAMILY_LENGTH, "family")
                .namedValue(genus, "genus")
                .maxLength(genus, TaxonomicGenus::value, MAX_GENUS_LENGTH, "genus")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames");
    }
}
