package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** The focus, its one-hop neighbours and the links among them; the focus node comes first. */
public record Neighbourhood(EntityRef focus, List<GraphNode> nodes, List<Relation> relations) implements ReadModel {

    /** True when the first node is the focus; vacuously true while the nodes are missing (counted on their own). */
    public boolean focusFirst() {
        if (nodes == null || nodes.isEmpty()) return nodes == null;
        GraphNode first = nodes.getFirst();
        return first != null && Objects.equals(focus, first.ref());
    }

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
                .valueObject(focus, "focus")
                .valueObjectCollection(nodes, "nodes")
                .valueObjectCollection(relations, "relations")
                .isTrue(focusFirst(), "focusFirst")
                .isTrue(relationEndsAreNodes(), "relationEndsAreNodes");
    }
}
