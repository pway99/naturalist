package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** A name EOL treats as another name for {@code acceptedTaxon}. */
public record EolSynonym(
        EolSynonymName name,
        EolTaxonName acceptedTaxon,
        String scientificName,
        String canonicalName,
        @Nullable String authorship,
        @Nullable EolRank rank,
        EolProvenance provenance
) implements NamedEntity<EolSynonymName> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .entityName(acceptedTaxon, "acceptedTaxon")
                .notBlank(scientificName, "scientificName")
                .notBlank(canonicalName, "canonicalName")
                .namedValueOrNull(rank, "rank")
                .valueObject(provenance, "provenance");
    }
}
