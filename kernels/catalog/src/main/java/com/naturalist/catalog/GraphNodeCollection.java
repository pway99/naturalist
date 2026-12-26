package com.naturalist.catalog;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The nodes of a {@link Neighbourhood} or {@link Surroundings}, in the order they were given. A null node is left out
 * and counted when the collection is built; a broken one is kept, for the consumer to observe and decide about.
 */
public final class GraphNodeCollection extends BehavioralCollection<GraphNode> {

    GraphNodeCollection(Collection<GraphNode> nodes) {
        super(nodes);
    }

    public static GraphNodeCollection of(Collection<GraphNode> nodes) {
        return new GraphNodeCollection(nodes);
    }

    public static GraphNodeCollection empty() {
        return new GraphNodeCollection(List.of());
    }

    /** True when the first node is {@code ref}'s; false when there are no nodes. */
    public boolean startsWith(EntityRef ref) {
        return stream().limit(1).anyMatch(node -> Objects.equals(ref, node.ref()));
    }
}
