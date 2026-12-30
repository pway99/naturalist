package com.naturalist.vertebrates;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Recorded facts of one kind, such as diets, each about a rank of its own. */
public abstract class VertebrateFactCollection<F extends VertebrateFact<?>> extends BehavioralCollection<F> {

    protected VertebrateFactCollection(Collection<F> items) {
        super(items);
    }

    /**
     * The fact that holds for the first of {@code ranks}, the rest being the ones above it, nearest first: its own where
     * one is recorded, else the nearest above it that {@link VertebrateFact#holdsBelow() holds below}. Empty when there is
     * none. A missing list, an invalid rank and a broken fact are counted at {@code WARN} and passed over.
     */
    public Optional<F> factFor(List<VertebrateRankName> ranks) {
        MethodObserver methodObserver = observer().forMethod("factFor");
        return methodObserver.validArguments(ranks, "ranks", Level.WARN, (i, rank) -> i.identifier(rank, "rank"))
                .flatMap(rank -> stream().filter(fact -> rank.equals(fact.subject())))
                .filter(methodObserver.validState(Level.WARN, (s, fact) -> s.namedEntity(fact, "fact")))
                .filter(fact -> fact.subject().equals(ranks.getFirst()) || fact.holdsBelow())
                .findFirst();
    }
}
