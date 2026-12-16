package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The catalogue links touching a set of entries and the entries at either end of them, each described when some
 * domain describes it. Unlike a {@link Neighbourhood} there is no focus: an entry of the set no link touches is
 * not a node.
 */
public record Surroundings(List<GraphNode> nodes, List<Relation> relations) implements ReadModel {

    /**
     * True when both ends of every relation are nodes; vacuously true while the nodes or relations are missing,
     * and a null element is left to the collection checks.
     */
    public boolean relationEndsAreNodes() {
        if (nodes == null || relations == null) return true;
        Set<EntityRef> refs = new HashSet<>();
        for (GraphNode node : nodes) {
            if (node != null) refs.add(node.ref());
        }
        for (Relation relation : relations) {
            if (relation != null && !(refs.contains(relation.from()) && refs.contains(relation.to()))) return false;
        }
        return true;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObjectCollection(nodes, "nodes")
                .valueObjectCollection(relations, "relations")
                .isTrue(relationEndsAreNodes(), "relationEndsAreNodes");
    }
}
