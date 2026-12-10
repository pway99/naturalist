package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.data.Page;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One EOL taxon as the browser shows it: the taxon, its path from Life ({@code null} when the hierarchy holds none),
 * one page of its children, its TraitBank facts ({@code null} when TraitBank holds none) and the names those facts
 * need.
 */
public record EolTaxonPage(
        EolTaxon taxon,
        @Nullable EolLineage lineage,
        Page<EolTaxon> children,
        @Nullable EolPageTraits traits,
        EolNames names
) implements ReadModel {

    /** True when TraitBank holds at least one fact for this page, its own or inherited. */
    public boolean hasFacts() {
        return traits != null && !traits.groups().isEmpty();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(taxon, "taxon")
                .readModelOrNull(lineage, "lineage")
                .valueObject(children, "children")
                .readModelOrNull(traits, "traits")
                .valueObject(names, "names");
    }
}
