package com.naturalist.authority.eol;

import java.util.Optional;

/**
 * What EOL knows about one taxon page, as the source text a rank description is written from: the taxon, its
 * lineage, how many taxa sit directly under it, and its TraitBank facts, each with the citation it came from.
 */
public interface EolRankSource {

    /** The facts and citations for the page; empty when the page is not in the Dynamic Hierarchy. */
    Optional<EolRankFacts> factsFor(EolPageId page);
}
