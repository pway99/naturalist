package com.naturalist.catalog;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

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

    /**
     * True when both ends of every link are among {@code nodes}; true when there are no links. Missing nodes are
     * counted at {@code WARN} and hold no end, so the answer is false. A node whose entry is invalid is counted and
     * holds no end either. Nothing else about a node is asked: one with a broken summary still says which entry it
     * stands for, and the record that holds the nodes judges it.
     */
    public boolean endsAreAmong(GraphNodeCollection nodes) {
        MethodObserver methodObserver = observer().forMethod("endsAreAmong");
        if (methodObserver.arguments(i -> i
                .notNull(nodes, "nodes"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        // not an unmodifiable set, which refuses to look up the null end a broken link may have
        Set<EntityRef> refs = nodes.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, node) -> i
                        .valueObject(node, "node", only(GraphNode::ref))))
                .map(GraphNode::ref)
                .collect(Collectors.toSet());
        return stream().allMatch(relation -> refs.contains(relation.from()) && refs.contains(relation.to()));
    }

    /** The links of {@code kind} that start at {@code entry}. */
    RelationCollection startingAt(EntityRef entry, LinkKind kind) {
        observer().arguments("startingAt", i -> i
                .valueObject(entry, "entry")
                .notNull(kind, "kind"))
                .throwWhenInvalid();
        return of(stream().filter(link -> link.kind() == kind && entry.equals(link.from())).toList());
    }

    /** The links of {@code kind} that end at {@code entry}. */
    RelationCollection endingAt(EntityRef entry, LinkKind kind) {
        observer().arguments("endingAt", i -> i
                .valueObject(entry, "entry")
                .notNull(kind, "kind"))
                .throwWhenInvalid();
        return of(stream().filter(link -> link.kind() == kind && entry.equals(link.to())).toList());
    }

    /** Why the links hold, when all of them have the same reason; null when they differ, or one has none. */
    @Nullable
    Description sharedWhy() {
        List<Optional<Description>> whys = stream()
                .map(link -> Optional.ofNullable(link.why()))
                .distinct()
                .toList();
        return whys.size() == 1 ? whys.getFirst().orElse(null) : null;
    }
}
