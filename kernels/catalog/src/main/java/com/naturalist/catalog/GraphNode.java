package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** A node of a {@link Neighbourhood}: a ref and, when some domain describes it, its summary. */
public record GraphNode(EntityRef ref, @Nullable NodeSummary summary) implements ValueObject {

    public boolean known() {
        return summary != null;
    }

    /** True when there is no summary, or the summary is of this node's own ref. */
    public boolean summaryDescribesRef() {
        return summary == null || Objects.equals(ref, summary.ref());
    }

    /**
     * True when both ends of every relation are among the nodes; vacuously true while the nodes or relations are
     * missing, and a null element is left to the collection checks. Shared by {@link Neighbourhood} and
     * {@link Surroundings}.
     */
    static boolean endsAreNodes(List<GraphNode> nodes, List<Relation> relations) {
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
                .valueObject(ref, "ref")
                .valueObjectOrNull(summary, "summary")
                .isTrue(summaryDescribesRef(), "summaryDescribesRef");
    }
}
