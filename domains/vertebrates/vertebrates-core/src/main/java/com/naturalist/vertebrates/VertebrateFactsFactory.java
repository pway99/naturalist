package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNestingQuery;
import com.naturalist.vertebrates.reptile.ReptileQuery;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Assembles what is known of one rank, from the facts recorded for it and for the ranks above it.
 *
 * <p>Each kind of fact is read for all of them in one batch, and its collection says which one holds for the rank
 * ({@link VertebrateFactCollection#factFor}).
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

    /**
     * The facts of the first of {@code ranks}, the rest being the ones above it, nearest first, up to {@code order}. The
     * list keeps that order, which decides whose fact is nearest.
     */
    VertebrateFacts factsOf(VertebrateOrder order, List<VertebrateRankName> ranks) {
        Set<VertebrateRankName> subjects = ranks == null ? null : new HashSet<>(ranks);
        observer.arguments("factsOf", i -> i
                .namedEntity(order, "order")
                .identifierSet(subjects, "ranks")
                .isTrue(endInTheOrder(ranks, order), "ranksEndInTheOrder"))
                .throwWhenInvalid();
        boolean bird = order.group() == VertebrateGroup.BIRD;
        boolean reptile = order.group() == VertebrateGroup.REPTILE;
        return new VertebrateFacts(
                ranks.getFirst(),
                order.group(),
                dietQuery.forSubjects(subjects).factFor(ranks).orElse(null),
                activityQuery.forSubjects(subjects).factFor(ranks).orElse(null),
                bird ? nestingQuery.forSubjects(subjects).factFor(ranks).orElse(null) : null,
                reptile ? reptileQuery.venoms().forSubjects(subjects).factFor(ranks).orElse(null) : null,
                reptile ? reptileQuery.births().forSubjects(subjects).factFor(ranks).orElse(null) : null);
    }

    private static boolean endInTheOrder(@Nullable List<VertebrateRankName> ranks, @Nullable VertebrateOrder order) {
        return ranks != null && order != null && !ranks.isEmpty() && order.name().equals(ranks.getLast());
    }
}
