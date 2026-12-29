package com.naturalist.clades;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.BehavioralMap;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.naturalist.observability.Rules.only;

/** Namespace for the multi-result return types of {@link CladeQuery}'s entity queries (ADR-020). */
public interface CladeEntityCollections {

    /**
     * Clade infos. Its placement checks answer for one clade against the others held here: the clade itself (any
     * element with its name) is never "another", so a save never collides with its own stored version, and an element
     * whose name or placement breaks its rules is counted at WARN and left out.
     */
    final class InfoCollection extends BehavioralCollection<CladeInfo> {

        InfoCollection(Collection<CladeInfo> items) {
            super(items);
        }

        public static InfoCollection of(Collection<CladeInfo> items) {
            return new InfoCollection(items);
        }

        public static InfoCollection empty() {
            return new InfoCollection(List.of());
        }

        /** Whether another clade here is a bookmark on the EOL node {@code info} bookmarks; never, for a between-rungs one. */
        public boolean sharesBookmarkWith(CladeInfo info) {
            MethodObserver methodObserver = observer().forMethod("sharesBookmarkWith");
            checked(methodObserver, info);
            return info.placement() instanceof CladeInfo.OnEol bookmark
                    && others(methodObserver, info).anyMatch(other -> other.placement() instanceof CladeInfo.OnEol theirs
                    && bookmark.node().equals(theirs.node()));
        }

        /**
         * Whether every other between-rungs clade here under {@code info}'s upper node gathers a lower set that holds
         * all of {@code info}'s, lies within it, or shares none of it; always, for a bookmark.
         */
        public boolean nestsOrStaysApartFrom(CladeInfo info) {
            MethodObserver methodObserver = observer().forMethod("nestsOrStaysApartFrom");
            checked(methodObserver, info);
            return !(info.placement() instanceof CladeInfo.BetweenRungs mine)
                    || lowerSetsUnder(methodObserver, info, mine).allMatch(theirs -> nestedOrDisjoint(mine.lower(), theirs));
        }

        /** Whether another between-rungs clade here has {@code info}'s very placement; never, for a bookmark. */
        public boolean duplicatesPlacementOf(CladeInfo info) {
            MethodObserver methodObserver = observer().forMethod("duplicatesPlacementOf");
            checked(methodObserver, info);
            return info.placement() instanceof CladeInfo.BetweenRungs mine
                    && lowerSetsUnder(methodObserver, info, mine).anyMatch(mine.lower()::equals);
        }

        /** Refuses what would break the placement checks: no info, or one whose name or placement breaks its rules. */
        private static void checked(MethodObserver methodObserver, CladeInfo info) {
            methodObserver.arguments(i -> i
                    .namedEntity(info, "info", only(CladeInfo::name, CladeInfo::placement)))
                    .throwWhenInvalid();
        }

        /**
         * The elements here other than {@code info}'s own; one whose name or placement breaks its rules is counted and
         * left out. One broken elsewhere still holds its place on the tree.
         */
        private Stream<CladeInfo> others(MethodObserver methodObserver, CladeInfo info) {
            return stream()
                    .filter(methodObserver.validState(Level.WARN, (s, other) -> s
                            .namedEntity(other, "other", only(CladeInfo::name, CladeInfo::placement))))
                    .filter(other -> !Objects.equals(info.name(), other.name()));
        }

        /** The lower sets of the other between-rungs clades here whose upper node is {@code mine}'s. */
        private Stream<Set<EolPageId>> lowerSetsUnder(MethodObserver methodObserver, CladeInfo info,
                                                      CladeInfo.BetweenRungs mine) {
            return others(methodObserver, info)
                    .map(CladeInfo::placement)
                    .filter(CladeInfo.BetweenRungs.class::isInstance)
                    .map(CladeInfo.BetweenRungs.class::cast)
                    .filter(theirs -> mine.upper().equals(theirs.upper()))
                    .map(CladeInfo.BetweenRungs::lower);
        }

        private static boolean nestedOrDisjoint(Set<EolPageId> a, Set<EolPageId> b) {
            return a.containsAll(b) || b.containsAll(a) || a.stream().noneMatch(b::contains);
        }
    }

    /** References grouped by the clade each recognises, so a reader can take one clade's references at a time. */
    final class ReferenceCollection extends BehavioralMap<CladeName, CladeReference> {

        ReferenceCollection(Collection<CladeReference> items) {
            super(items, CladeReference::clade);
        }

        public static ReferenceCollection of(Collection<CladeReference> items) {
            return new ReferenceCollection(items);
        }

        public static ReferenceCollection empty() {
            return new ReferenceCollection(List.of());
        }

        /** The references recognising {@code clade}; empty when it has none here, or is no valid name (counted at WARN). */
        public Set<CladeReference> forClade(CladeName clade) {
            return observer().arguments("forClade", i -> i
                    .entityName(clade, "clade"))
                    .observe(Level.WARN)
                    .whenValid(() -> Set.copyOf(elementsForKey(clade)))
                    .otherwise(Set::of);
        }

        /** The ids of the references here whose citation is not among {@code wanted}: what a save deletes. */
        public Set<CladeReferenceId> droppedFor(Set<CitationName> wanted) {
            MethodObserver methodObserver = observer().forMethod("droppedFor");
            methodObserver.arguments(i -> i
                    .entityNameCollection(wanted, "wanted"))
                    .throwWhenInvalid();
            return held(methodObserver)
                    .filter(reference -> !wanted.contains(reference.citation()))
                    .map(CladeReference::id)
                    .collect(Collectors.toSet());
        }

        /**
         * The references among {@code wanted} whose citation no reference here names: what a save inserts. A citation
         * already held keeps its stored reference, and so its id.
         */
        public Set<CladeReference> addedFor(Set<CladeReference> wanted) {
            MethodObserver methodObserver = observer().forMethod("addedFor");
            methodObserver.arguments(i -> i
                    .observableCollection(wanted, "wanted"))
                    .throwWhenInvalid();
            Set<CitationName> held = held(methodObserver).map(CladeReference::citation).collect(Collectors.toSet());
            return wanted.stream()
                    .filter(reference -> !held.contains(reference.citation()))
                    .collect(Collectors.toUnmodifiableSet());
        }

        /** The valid references here; each invalid one is counted and left out. */
        private Stream<CladeReference> held(MethodObserver methodObserver) {
            return stream()
                    .filter(methodObserver.validState(Level.WARN, (s, reference) -> s.observable(reference, "held")));
        }
    }
}
