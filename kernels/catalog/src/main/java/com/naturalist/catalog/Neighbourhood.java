package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * The focus, its one-hop neighbours and the links among them; the focus node comes first.
 *
 * @param complete false when some domain could not answer for its links or its entries, so that more may be known than
 *                 is here
 */
public record Neighbourhood(EntityRef focus, GraphNodeCollection nodes, RelationCollection relations, boolean complete)
        implements ReadModel {

    /** True when the nodes and the relations are both there, whatever state each one is in. */
    public boolean hasItsParts() {
        return nodes != null && relations != null;
    }

    /** True when the first node is the focus; vacuously true while the nodes are missing (counted on their own). */
    public boolean focusFirst() {
        return nodes == null || nodes.startsWith(focus);
    }

    /** True when both ends of every relation are nodes; vacuously true while a part is missing (counted on its own). */
    public boolean relationEndsAreNodes() {
        return !hasItsParts() || relations.endsAreAmong(nodes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(focus, "focus")
                .behavioralCollection(nodes, "nodes")
                .behavioralCollection(relations, "relations")
                .isTrue(focusFirst(), "focusFirst")
                .isTrue(relationEndsAreNodes(), "relationEndsAreNodes");
    }
}
