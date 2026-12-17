package com.naturalist.arachnids;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Published when plant ranks hold the placeholder and should be described in the background: the arachnids domain's
 * worker describes them from what EOL knows of their pages.
 */
public record ArachnidRanksToDescribe(Set<ArachnidRankName> ranks) implements ValueObject {

    public ArachnidRanksToDescribe {
        ranks = ranks == null ? null : Set.copyOf(ranks);
    }

    public static ArachnidRanksToDescribe of(Set<ArachnidRankName> ranks) {
        return new ArachnidRanksToDescribe(ranks);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(ranks, "ranks");
    }
}
