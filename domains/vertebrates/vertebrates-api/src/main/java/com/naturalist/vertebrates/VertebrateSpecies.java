package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * A catalogued vertebrate species, the leaf of the chain under {@link VertebrateGenus}. It holds only what every
 * vertebrate species has; what one eats, how it nests or whether it is venomous are records of their own
 * ({@link VertebrateFact}), which any rank may carry.
 * <p>
 * An empty {@code commonNames} means no common name is recorded yet, not that none exists.
 */
public record VertebrateSpecies(
        VertebrateSpeciesName name,
        VertebrateGenusName genusName,
        TaxonomicSpecies epithet,
        Description description,
        Set<CommonName> commonNames,
        @Nullable EolPageId eolPage
) implements NamedEntity<VertebrateSpeciesName> {

    /** The longest epithet the store holds (the {@code vertebrate_species.epithet} column). */
    public static final Integer MAX_EPITHET_LENGTH = 128;

    public VertebrateSpecies withDescription(Description value) {
        return new VertebrateSpecies(name, genusName, epithet, value, commonNames, eolPage);
    }

    /** This rank with its EOL page set (or cleared, when {@code null}). */
    public VertebrateSpecies withEolPage(@Nullable EolPageId value) {
        return new VertebrateSpecies(name, genusName, epithet, description, commonNames, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityName(genusName, "genusName")
                .namedValue(epithet, "epithet")
                .maxLength(epithet, TaxonomicSpecies::value, MAX_EPITHET_LENGTH, "epithet")
                .valueObject(description, "description")
                .valueObjectCollection(commonNames, "commonNames")
                .namedValueOrNull(eolPage, "eolPage");
    }
}
