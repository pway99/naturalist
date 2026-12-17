package com.naturalist.authority.eol;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What EOL knows about taxon pages, as the source text a rank description is written from: the taxon, its
 * lineage, how many taxa sit directly under it, and its TraitBank facts, each with the citation it came from.
 */
public interface EolRankSource {

    /**
     * The facts and citations for each page, in a fixed number of reads however many pages; a page that is not in the
     * Dynamic Hierarchy is absent from the map.
     */
    Map<EolPageId, EolRankFacts> factsFor(Set<EolPageId> pages);

    /** The facts and citations for the page; empty when the page is not in the Dynamic Hierarchy. */
    default Optional<EolRankFacts> factsFor(EolPageId page) {
        // a null page is handed to the set form, which refuses it
        Set<EolPageId> one = new LinkedHashSet<>();
        one.add(page);
        return Optional.ofNullable(factsFor(one).get(page));
    }
}
