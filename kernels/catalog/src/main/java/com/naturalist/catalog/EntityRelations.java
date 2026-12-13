package com.naturalist.catalog;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A domain's contribution to the cross-domain relationship graph: the links it owns and the
 * summaries of the entries it describes. Implementations answer set-based reads in one batch.
 */
public interface EntityRelations {

    DomainId domain();

    /** This domain's focusable entry named by slug (species, program, compound), or empty. */
    Optional<EntityRef> resolve(String slug);

    /**
     * Links this domain owns with {@code from} or {@code to} in {@code refs}. For an owned species in
     * {@code refs} it also returns the links its genus and family own, re-sourced to the species with
     * {@code inheritedFrom} set.
     */
    Stream<Relation> relationsTouching(Set<EntityRef> refs);

    /** Summaries for the refs this domain owns. Refs it does not own, or does not have, are omitted. */
    Stream<NodeSummary> describe(Set<EntityRef> refs);
}
