package com.naturalist.authority.eol;

import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.hierarchy.EolLineage;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * What EOL knows about taxon pages, as the source text a rank description is written from: the taxon, its
 * lineage, how many taxa sit directly under it, and its TraitBank facts, each with the citation it came from.
 */
public interface EolRankSource {

    /**
     * The facts and citations for each page, in a fixed number of reads however many pages; a page that is not in the
     * Dynamic Hierarchy has none in the collection.
     */
    RankFactsCollection factsFor(Set<EolPageId> pages);

    /**
     * As {@link #factsFor(Set)}, for pages on a lineage the caller has already read (a placement's): each page's
     * lineage is {@code lineage} cut at the page's step, so an implementation need not read the hierarchy's lineages
     * again. A page with no step on {@code lineage} has none in the collection.
     */
    default RankFactsCollection factsFor(EolLineage lineage, Set<EolPageId> pages) {
        // null arguments are handed to the set form, which refuses them
        Set<EolPageId> onLineage = new LinkedHashSet<>();
        if (lineage != null && lineage.steps() != null && pages != null) {
            lineage.steps().stream()
                    .filter(step -> step != null && step.pageId() != null && pages.contains(step.pageId()))
                    .forEach(step -> onLineage.add(step.pageId()));
        }
        return factsFor(lineage == null || pages == null ? null : onLineage);
    }

    /** The facts and citations for the page; empty when the page is not in the Dynamic Hierarchy. */
    default Optional<EolRankFacts> factsFor(EolPageId page) {
        // a null page is handed to the set form, which refuses it
        Set<EolPageId> one = new LinkedHashSet<>();
        one.add(page);
        return factsFor(one).forPage(page);
    }
}
