package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.data.Page;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** Every fact of one kind on a taxon's page, a page at a time: own facts first, then inherited ones. */
public record EolFactsPage(
        EolTaxon taxon,
        EolTerm predicate,
        Page<EolPageTraits.Entry> facts,
        EolNames names
) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(taxon, "taxon")
                .namedEntity(predicate, "predicate")
                .valueObject(facts, "facts")
                .valueObject(names, "names");
    }
}
