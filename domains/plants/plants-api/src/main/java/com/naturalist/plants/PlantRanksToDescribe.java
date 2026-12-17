package com.naturalist.plants;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Published when plant ranks hold the placeholder and should be described in the background: the plants domain's
 * worker describes them from what EOL knows of their pages.
 */
public record PlantRanksToDescribe(Set<PlantRankName> ranks) implements ValueObject {

    public PlantRanksToDescribe {
        ranks = ranks == null ? null : Set.copyOf(ranks);
    }

    public static PlantRanksToDescribe of(Set<PlantRankName> ranks) {
        return new PlantRanksToDescribe(ranks);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(ranks, "ranks");
    }
}
