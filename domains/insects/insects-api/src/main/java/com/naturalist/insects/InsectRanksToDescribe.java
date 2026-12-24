package com.naturalist.insects;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Request;
import com.naturalist.observability.Constraints;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Asks for descriptions in the background, when insect ranks hold the placeholder: the insects domain's
 * worker describes them from what EOL knows of their pages.
 */
public record InsectRanksToDescribe(Set<InsectRankName> ranks) implements Request {

    public InsectRanksToDescribe {
        // copied without throwing: a null element is refused by invariants() where the request is used
        ranks = ranks == null ? null : Collections.unmodifiableSet(new LinkedHashSet<InsectRankName>(ranks));
    }

    public static InsectRanksToDescribe of(Set<InsectRankName> ranks) {
        return new InsectRanksToDescribe(ranks);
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
     * Every rank named is an order, a family, a genus or a species: the ranks the background description writes (a
     * subspecies is not). The identification receivers queue only orders, families and genera (they describe the
     * identified species inline); a species is asked for only by the admin's Redescribe button.
     */
    private boolean rankDescribable() {
        return ranks == null || ranks.stream().allMatch(rank -> rank instanceof InsectOrderName
                || rank instanceof InsectFamilyName || rank instanceof InsectGenusName
                || rank instanceof InsectSpeciesName);
    }
}
