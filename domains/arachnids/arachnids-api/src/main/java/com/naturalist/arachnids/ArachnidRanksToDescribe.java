package com.naturalist.arachnids;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Published when arachnid ranks hold the placeholder and should be described in the background: the arachnids domain's
 * worker describes them from what EOL knows of their pages.
 */
public record ArachnidRanksToDescribe(Set<ArachnidRankName> ranks) implements ValueObject {

    public ArachnidRanksToDescribe {
        // copied without throwing: a null element is refused by invariants() where the event is used
        ranks = ranks == null ? null : Collections.unmodifiableSet(new LinkedHashSet<ArachnidRankName>(ranks));
    }

    public static ArachnidRanksToDescribe of(Set<ArachnidRankName> ranks) {
        return new ArachnidRanksToDescribe(ranks);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(ranks, "ranks")
                .whenNotNull(ranks, c -> c
                        .entityNameCollection(ranks.stream().map(rank -> (EntityName) rank).toList(), "ranks"))
                .isTrue(rankDescribable(), "rankDescribable");
    }

    /**
     * Every rank named is an order, a family, a genus or a species: the ranks the background description writes.
     * The receiver publishes the ranks an identification leaves holding the placeholder, the identified species
     * included; the admin's Redescribe button publishes one rank of any kind.
     */
    private boolean rankDescribable() {
        return ranks == null || ranks.stream().allMatch(rank -> rank instanceof ArachnidOrderName
                || rank instanceof ArachnidFamilyName || rank instanceof ArachnidGenusName
                || rank instanceof ArachnidSpeciesName);
    }
}
