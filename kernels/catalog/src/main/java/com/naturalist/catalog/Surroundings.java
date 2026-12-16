package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * The catalogue links touching a set of entries and the entries at either end of them, each described when some
 * domain describes it. Unlike a {@link Neighbourhood} there is no focus: an entry of the set no link touches is
 * not a node.
 */
public record Surroundings(List<GraphNode> nodes, List<Relation> relations) implements ReadModel {

    /** True when both ends of every relation are nodes; see {@link GraphNode#endsAreNodes}. */
    public boolean relationEndsAreNodes() {
        return GraphNode.endsAreNodes(nodes, relations);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObjectCollection(nodes, "nodes")
                .valueObjectCollection(relations, "relations")
                .isTrue(relationEndsAreNodes(), "relationEndsAreNodes");
    }
}
