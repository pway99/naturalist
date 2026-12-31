package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.data.Page;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Every fact of one kind on an EOL page, a page at a time: own facts first, then inherited ones. {@code taxon} is
 * {@code null} when the imported hierarchy does not hold the page.
 */
public record EolFactsPage(
        EolPageId page,
        @Nullable EolTaxon taxon,
        EolTerm predicate,
        Page<EolPageTraits.Entry> facts,
        EolNames names
) implements ReadModel {

    /** The taxon's canonical name, else the page by its id. */
    public String title() {
        return taxon == null ? "EOL page " + NamedValues.value(page) : taxon.canonicalName();
    }

    /** True when the taxon, if the hierarchy holds one, is the one on this page. */
    public boolean taxonIsOfPage() {
        return taxon == null || (page != null && page.equals(taxon.pageId()));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .namedEntityOrNull(taxon, "taxon")
                .isTrue(taxonIsOfPage(), "taxonIsOfPage")
                .namedEntity(predicate, "predicate")
                .valueObject(facts, "facts")
                .valueObject(names, "names");
    }
}
