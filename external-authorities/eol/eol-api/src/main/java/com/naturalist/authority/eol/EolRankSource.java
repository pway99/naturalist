package com.naturalist.authority.eol;

import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.observability.Observer;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * What EOL knows about taxon pages, as the source text a rank description is written from: the taxon, its
 * lineage, how many taxa sit directly under it, and its TraitBank facts, each with the citation it came from.
 */
public interface EolRankSource {

    Observer observer = Observer.forClass(EolRankSource.class);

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
        observer.arguments("factsFor", i -> i
                .readModel(lineage, "lineage")
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        Set<EolPageId> onLineage = new LinkedHashSet<>();
        lineage.steps().stream()
                .filter(step -> step.pageId() != null && pages.contains(step.pageId()))
                .forEach(step -> onLineage.add(step.pageId()));
        return factsFor(onLineage);
    }

    /** The facts and citations for the page; empty when the page is not in the Dynamic Hierarchy. */
    default Optional<EolRankFacts> factsFor(EolPageId page) {
        observer.arguments("factsFor", i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return factsFor(Set.of(page)).forPage(page);
    }
}
