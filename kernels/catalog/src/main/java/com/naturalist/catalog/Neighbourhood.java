package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** The focus, its one-hop neighbours and the links among them; the focus node comes first. */
public record Neighbourhood(EntityRef focus, List<GraphNode> nodes, List<Relation> relations) implements ReadModel {

    /** True when the first node is the focus; vacuously true while the nodes are missing (counted on their own). */
    public boolean focusFirst() {
        if (nodes == null || nodes.isEmpty()) return nodes == null;
        GraphNode first = nodes.getFirst();
        return first != null && Objects.equals(focus, first.ref());
    }

    /** True when both ends of every relation are nodes; see {@link GraphNode#endsAreNodes}. */
    public boolean relationEndsAreNodes() {
        return GraphNode.endsAreNodes(nodes, relations);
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
