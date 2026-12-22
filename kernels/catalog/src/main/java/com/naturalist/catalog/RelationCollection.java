package com.naturalist.catalog;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The links of a {@link Neighbourhood} or {@link Surroundings}, in the order they were given. A null link is left out
 * and counted when the collection is built; a broken one is kept, for the consumer to observe and decide about.
 */
public final class RelationCollection extends BehavioralCollection<Relation> {

    RelationCollection(Collection<Relation> relations) {
        super(relations);
    }

    public static RelationCollection of(Collection<Relation> relations) {
        return new RelationCollection(relations);
    }

    public static RelationCollection empty() {
        return new RelationCollection(List.of());
    }

    /** True when both ends of every link are among {@code nodes}; true when there are no links. */
    public boolean endsAreAmong(GraphNodeCollection nodes) {
        // a HashSet, since a broken link may have a null end, which an unmodifiable set refuses to look up
        Set<EntityRef> refs = new HashSet<>(nodes.refs());
        return stream().allMatch(relation -> refs.contains(relation.from()) && refs.contains(relation.to()));
    }
}
