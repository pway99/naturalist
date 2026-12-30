package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinnaeanGenus;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued vertebrate genus, between {@link VertebrateFamily} and {@link VertebrateSpecies}.
 * <p>
 * {@code familyName} is the typed reference to the parent. The {@code family} epithet is carried beside it so that a
 * chain check (it must equal the parent's) needs no second read. The order is two rungs up and is not carried.
 */
public record VertebrateGenus(
        VertebrateGenusName name,
        VertebrateFamilyName familyName,
        TaxonomicFamily family,
        TaxonomicGenus genus,
        Description description,
        Set<CommonName> commonNames,
        @Nullable EolPageId eolPage
) implements NamedEntity<VertebrateGenusName>, LinnaeanGenus<VertebrateFamilyName> {

    /** The longest taxonomic family the store holds (the {@code vertebrate_genus.taxonomic_family} column). */
    public static final Integer MAX_FAMILY_LENGTH = 128;

    /** The longest taxonomic genus the store holds (the {@code vertebrate_genus.taxonomic_genus} column). */
    public static final Integer MAX_GENUS_LENGTH = 128;

    public VertebrateGenus withDescription(Description value) {
        return new VertebrateGenus(name, familyName, family, genus, value, commonNames, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public VertebrateGenus withEolPage(@Nullable EolPageId value) {
        return new VertebrateGenus(name, familyName, family, genus, description, commonNames, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityName(familyName, "familyName")
                .namedValue(family, "family")
                .maxLength(family, TaxonomicFamily::value, MAX_FAMILY_LENGTH, "family")
                .namedValue(genus, "genus")
                .maxLength(genus, TaxonomicGenus::value, MAX_GENUS_LENGTH, "genus")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .namedValueOrNull(eolPage, "eolPage");
    }
}
