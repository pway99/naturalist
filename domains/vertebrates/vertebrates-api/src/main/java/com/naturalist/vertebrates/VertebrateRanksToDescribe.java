package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Request;
import com.naturalist.observability.Constraints;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Asks for descriptions in the background, when vertebrate ranks hold the placeholder: the vertebrates domain's
 * worker describes them from what EOL knows of their pages.
 */
public record VertebrateRanksToDescribe(Set<VertebrateRankName> ranks) implements Request {

    public VertebrateRanksToDescribe {
        // copied without throwing: a null element is refused by invariants() where the request is used
        ranks = ranks == null ? null : Collections.unmodifiableSet(new LinkedHashSet<VertebrateRankName>(ranks));
    }

    public static VertebrateRanksToDescribe of(Set<VertebrateRankName> ranks) {
        return new VertebrateRanksToDescribe(ranks);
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
     * The receiver asks for the ranks an identification leaves holding the placeholder, the identified species
     * included; the admin's Redescribe button asks for one rank of any kind.
     */
    private boolean rankDescribable() {
        return ranks == null || ranks.stream().allMatch(rank -> rank instanceof VertebrateOrderName
                || rank instanceof VertebrateFamilyName || rank instanceof VertebrateGenusName
                || rank instanceof VertebrateSpeciesName);
    }
}
