package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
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

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .valueObjectOrNull(summary, "summary")
                .isTrue(summaryDescribesRef(), "summaryDescribesRef");
    }
}
