package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Published when insect ranks hold the placeholder and should be described in the background: the insects domain's
 * worker describes them from what EOL knows of their pages.
 */
public record InsectRanksToDescribe(Set<InsectRankName> ranks) implements ValueObject {

    public InsectRanksToDescribe {
        ranks = ranks == null ? null : Set.copyOf(ranks);
    }

    public static InsectRanksToDescribe of(Set<InsectRankName> ranks) {
        return new InsectRanksToDescribe(ranks);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(ranks, "ranks");
    }
}
