package com.naturalist.vertebrates;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNestingQuery;
import com.naturalist.vertebrates.reptile.ReptileQuery;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assembles what is known of one rank, from the facts recorded for it and for the ranks above it.
 *
 * <p>A fact comes from the nearest rank that has one ({@link #nearest}). Venom is stricter ({@link #venomFor}).
 */
@DomainService
class VertebrateFactsFactory {

    private static final Observer observer = Observer.forClass(VertebrateFactsFactory.class);

    private final VertebrateQuery.DietQuery dietQuery;
    private final VertebrateQuery.ActivityQuery activityQuery;
    private final BirdNestingQuery nestingQuery;
    private final ReptileQuery reptileQuery;

    VertebrateFactsFactory(VertebrateQuery.DietQuery dietQuery,
                           VertebrateQuery.ActivityQuery activityQuery,
                           BirdNestingQuery nestingQuery,
                           ReptileQuery reptileQuery) {
        this.dietQuery = dietQuery;
        this.activityQuery = activityQuery;
        this.nestingQuery = nestingQuery;
        this.reptileQuery = reptileQuery;
    }

    /** The facts of the first of {@code ranks}, the rest being the ones above it, nearest first, up to {@code order}. */
    VertebrateFacts factsOf(VertebrateOrder order, List<VertebrateRankName> ranks) {
        MethodObserver methodObserver = observer.forMethod("factsOf");
        methodObserver.arguments(i -> i
                .namedEntity(order, "order")
                .identifierSet(ranks == null ? null : new LinkedHashSet<>(ranks), "ranks")
                .isTrue(ranks != null && order != null && !ranks.isEmpty() && order.name().equals(ranks.getLast()),
                        "ranksEndInTheOrder"))
                .throwWhenInvalid();
        Set<VertebrateRankName> subjects = Set.copyOf(ranks);
        boolean bird = order.group() == VertebrateGroup.BIRD;
        boolean reptile = order.group() == VertebrateGroup.REPTILE;
        return new VertebrateFacts(
                ranks.getFirst(),
                order.group(),
                nearest(ranks, byRank(dietQuery.forSubjects(subjects), methodObserver)),
                nearest(ranks, byRank(activityQuery.forSubjects(subjects), methodObserver)),
                bird ? nearest(ranks, byRank(nestingQuery.forSubjects(subjects), methodObserver)) : null,
                reptile ? venomFor(ranks, byRank(reptileQuery.venoms().forSubjects(subjects), methodObserver)) : null,
                reptile ? nearest(ranks, byRank(reptileQuery.births().forSubjects(subjects), methodObserver)) : null);
    }

    /** The first fact met going up {@code ranks}, or null when none of them has one. */
    private static <F> @Nullable F nearest(List<VertebrateRankName> ranks, Map<VertebrateRankName, F> facts) {
        for (VertebrateRankName rank : ranks) {
            if (facts.containsKey(rank)) {
                return facts.get(rank);
            }
        }
        return null;
    }

    /**
     * The rank's own venom record, whatever it says; without one, the nearest {@link VenomStatus#DANGEROUS} one above.
     * {@code MILD} and {@code NOT_VENOMOUS} count for the rank they were recorded for and no other, since either could
     * play down a dangerous relative.
     */
    private static @Nullable ReptileVenom venomFor(List<VertebrateRankName> ranks,
                                                   Map<VertebrateRankName, ReptileVenom> venoms) {
        ReptileVenom own = venoms.get(ranks.getFirst());
        if (own != null) {
            return own;
        }
        for (VertebrateRankName rank : ranks) {
            ReptileVenom venom = venoms.get(rank);
            if (venom != null && venom.status() == VenomStatus.DANGEROUS) {
                return venom;
            }
        }
        return null;
    }

    /** The recorded facts by the rank they are about; a broken record is counted and left out. */
    private static <F extends VertebrateFact<?>> Map<VertebrateRankName, F> byRank(BehavioralCollection<F> facts,
                                                                                   MethodObserver methodObserver) {
        Map<VertebrateRankName, F> byRank = new HashMap<>();
        methodObserver.validState(facts, "facts", Level.WARN, (i, fact) -> i.namedEntity(fact, "fact"))
                .forEach(fact -> byRank.put(fact.subject(), fact));
        return byRank;
    }
}
