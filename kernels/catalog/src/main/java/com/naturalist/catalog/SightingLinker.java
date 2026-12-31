package com.naturalist.catalog;

import org.jspecify.annotations.Nullable;

/**
 * Where a naturalist records seeing an entry of the relationship graph. The journal answers it: what can be recorded as
 * a sighting is its rule, so nothing that draws the graph decides it.
 */
public interface SightingLinker {

    /**
     * The address that records a sighting of {@code ref}, or null for what cannot be seen as an organism,
     * or what the form that records it cannot take.
     *
     * @param label what the graph calls the entry
     * @param known whether a domain describes the entry
     */
    @Nullable
    String linkFor(EntityRef ref, DisplayName label, boolean known);
}
