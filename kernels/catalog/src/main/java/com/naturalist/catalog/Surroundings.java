package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * The catalogue links touching a set of entries and the entries at either end of them, each described when some
 * domain describes it. Unlike a {@link Neighbourhood} there is no focus: an entry of the set no link touches is
 * not a node.
 */
public record Surroundings(GraphNodeCollection nodes, RelationCollection relations) implements ReadModel {

    /** True when the nodes and the relations are both there, whatever state each one is in. */
    public boolean hasItsParts() {
        return nodes != null && relations != null;
    }

    /** True when both ends of every relation are nodes; vacuously true while a part is missing (counted on its own). */
    public boolean relationEndsAreNodes() {
        return !hasItsParts() || relations.endsAreAmong(nodes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .behavioralCollection(nodes, "nodes")
                .behavioralCollection(relations, "relations")
                .isTrue(relationEndsAreNodes(), "relationEndsAreNodes");
    }
}
