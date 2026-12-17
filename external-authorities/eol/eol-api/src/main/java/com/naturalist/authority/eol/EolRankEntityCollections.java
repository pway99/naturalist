package com.naturalist.authority.eol;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Namespace for {@link EolRankSource}'s {@link BehavioralCollection} return types. One file per namespace, nested types
 * for everything inside (ADR-020).
 */
public interface EolRankEntityCollections {

    /** The facts {@link EolRankSource} read for some pages, one per page it could answer for. */
    final class RankFactsCollection extends BehavioralCollection<EolRankFacts> {

        private static final Observer observer = Observer.forClass(RankFactsCollection.class);

        RankFactsCollection(Collection<EolRankFacts> items) {
            super(items);
        }

        public static RankFactsCollection of(Collection<EolRankFacts> items) {
            return new RankFactsCollection(items);
        }

        public static RankFactsCollection empty() {
            return new RankFactsCollection(List.of());
        }

        /** The facts of the page; empty when this collection holds none for it. */
        public Optional<EolRankFacts> forPage(EolPageId page) {
            if (observer.arguments("forPage", i -> i
                    .namedValue(page, "page"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return Optional.empty();
            }
            return stream().filter(facts -> Objects.equals(facts.page(), page)).findFirst();
        }
    }
}
