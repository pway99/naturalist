package com.naturalist.vertebrates;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.Named;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNestingQuery;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.VenomCollection;
import com.naturalist.vertebrates.reptile.ReptileQuery;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import com.naturalist.vertebrates.reptile.VenomStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Assembles what is known of one rank. The ranks above it are walked once, up to the order that says whether it is a
 * bird or a reptile, and each kind of fact is then read for all of them in one batch.
 *
 * <p>A fact comes from the nearest rank that has one. Venom is stricter: a rank with no record of its own takes only a
 * {@link VenomStatus#DANGEROUS} one from above. {@code MILD} and {@code NOT_VENOMOUS} count for the rank they were
 * recorded for and no other, since either could play down a dangerous relative.
 */
@DomainService
class VertebrateFactsFactory {

    private static final Observer observer = Observer.forClass(VertebrateFactsFactory.class);

    private final VertebrateQuery.OrderQuery orderQuery;
    private final VertebrateQuery.FamilyQuery familyQuery;
    private final VertebrateQuery.GenusQuery genusQuery;
    private final VertebrateQuery.SpeciesQuery speciesQuery;
    private final VertebrateQuery.DietQuery dietQuery;
    private final VertebrateQuery.ActivityQuery activityQuery;
    private final BirdNestingQuery nestingQuery;
    private final ReptileQuery reptileQuery;

    VertebrateFactsFactory(VertebrateQuery.OrderQuery orderQuery,
                           VertebrateQuery.FamilyQuery familyQuery,
                           VertebrateQuery.GenusQuery genusQuery,
                           VertebrateQuery.SpeciesQuery speciesQuery,
                           VertebrateQuery.DietQuery dietQuery,
                           VertebrateQuery.ActivityQuery activityQuery,
                           BirdNestingQuery nestingQuery,
                           ReptileQuery reptileQuery) {
        this.orderQuery = orderQuery;
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
        this.dietQuery = dietQuery;
        this.activityQuery = activityQuery;
        this.nestingQuery = nestingQuery;
        this.reptileQuery = reptileQuery;
    }

    /**
     * Empty when the store lacks {@code rank}, which is the caller's input and not counted. A rank above it that the
     * store lacks is our own data out of step: counted at {@code WARN}, and empty too.
     */
    Optional<VertebrateFacts> factsOf(VertebrateRankName rank) {
        MethodObserver methodObserver = observer.forMethod("factsOf");
        methodObserver.arguments(i -> i
                .identifier(rank, "rank"))
                .throwWhenInvalid();
        List<VertebrateRankName> ranks = new ArrayList<>();
        return orderOf(rank, ranks, methodObserver)
                .map(order -> assemble(rank, order.group(), ranks, methodObserver));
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
        return assemble(ranks.getFirst(), order.group(), ranks, methodObserver);
    }

    /** The order {@code rank} belongs to, adding to {@code ranks} each one passed on the way, nearest first. */
    private Optional<VertebrateOrder> orderOf(VertebrateRankName rank, List<VertebrateRankName> ranks,
                                              MethodObserver methodObserver) {
        boolean named = ranks.isEmpty();
        ranks.add(rank);
        return switch (rank) {
            case VertebrateSpeciesName species -> found(speciesQuery.getByName(species), named, methodObserver)
                    .flatMap(it -> orderOf(it.genusName(), ranks, methodObserver));
            case VertebrateGenusName genus -> found(genusQuery.getByName(genus), named, methodObserver)
                    .flatMap(it -> orderOf(it.familyName(), ranks, methodObserver));
            case VertebrateFamilyName family -> found(familyQuery.getByName(family), named, methodObserver)
                    .flatMap(it -> orderOf(it.orderName(), ranks, methodObserver));
            case VertebrateOrderName order -> found(orderQuery.getByName(order), named, methodObserver);
        };
    }

    private static <T extends Named<?>> Optional<T> found(Optional<T> rank, boolean named,
                                                          MethodObserver methodObserver) {
        if (!named) {
            methodObserver.state(i -> i
                    .isPresent(rank, "rankAbove"))
                    .observe(Level.WARN);
        }
        return rank.filter(methodObserver.validState(Level.WARN, (i, it) -> i.namedEntity(it, "storedRank")));
    }

    private VertebrateFacts assemble(VertebrateRankName rank, VertebrateGroup group, List<VertebrateRankName> ranks,
                                     MethodObserver methodObserver) {
        Set<VertebrateRankName> subjects = Set.copyOf(ranks);
        boolean bird = group == VertebrateGroup.BIRD;
        boolean reptile = group == VertebrateGroup.REPTILE;
        return new VertebrateFacts(
                rank,
                group,
                nearest(dietQuery.forSubjects(subjects), ranks, methodObserver),
                nearest(activityQuery.forSubjects(subjects), ranks, methodObserver),
                bird ? nearest(nestingQuery.forSubjects(subjects), ranks, methodObserver) : null,
                reptile ? venomOf(rank, reptileQuery.venoms().forSubjects(subjects), ranks, methodObserver) : null,
                reptile ? nearest(reptileQuery.births().forSubjects(subjects), ranks, methodObserver) : null);
    }

    private static @Nullable ReptileVenom venomOf(VertebrateRankName rank, VenomCollection venoms,
                                                  List<VertebrateRankName> ranks, MethodObserver methodObserver) {
        return nearest(valid(venoms, methodObserver)
                .filter(venom -> rank.equals(venom.subject()) || venom.status() == VenomStatus.DANGEROUS), ranks);
    }

    private static <F extends VertebrateFact<?>> @Nullable F nearest(BehavioralCollection<F> facts,
                                                                     List<VertebrateRankName> ranks,
                                                                     MethodObserver methodObserver) {
        return nearest(valid(facts, methodObserver), ranks);
    }

    private static <F extends VertebrateFact<?>> Stream<F> valid(BehavioralCollection<F> facts,
                                                                 MethodObserver methodObserver) {
        return methodObserver.validState(facts, "facts", Level.WARN, (i, fact) -> i.namedEntity(fact, "fact"));
    }

    private static <F extends VertebrateFact<?>> @Nullable F nearest(Stream<F> facts, List<VertebrateRankName> ranks) {
        return facts.min(Comparator.comparingInt(fact -> ranks.indexOf(fact.subject())))
                .orElse(null);
    }
}
