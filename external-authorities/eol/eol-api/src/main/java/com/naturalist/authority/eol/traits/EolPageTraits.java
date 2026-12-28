package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One taxon page's facts for the browser, grouped by predicate. Each {@link Group} counts the page's own records and
 * the records it inherits from another page, and holds the first {@link #FIRST_PER_GROUP} of them, own first; the
 * rest are paged through {@code EolTraitQuery.TraitQuery#forPage}. {@code terms} holds, by URI, every term the
 * entries use beside their predicate ({@link EolTrait#termsUsed()}) that storage holds, so a page can label each
 * value without another read.
 */
public record EolPageTraits(EolPageId page, List<Group> groups, Map<EolTermUri, EolTerm> terms) implements ReadModel {

    /** How many entries each group holds; the rest are paged. */
    public static final int FIRST_PER_GROUP = 5;

    private static final Observer observer = Observer.forClass(EolPageTraits.class);

    /** A missing list or map is held as an empty one, and counted at WARN. */
    public EolPageTraits {
        MethodObserver methodObserver = observer.forMethod("constructor");
        List<Group> givenGroups = groups;
        groups = methodObserver.arguments(i -> i
                .notNull(givenGroups, "groups"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableList(new ArrayList<>(givenGroups)))
                .otherwise(List::of);
        Map<EolTermUri, EolTerm> givenTerms = terms;
        terms = methodObserver.arguments(i -> i
                .notNull(givenTerms, "terms"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableMap(new LinkedHashMap<>(givenTerms)))
                .otherwise(Map::of);
    }

    /** True when every term is keyed by its own URI. */
    public boolean termsKeyedByTheirUri() {
        return terms.entrySet().stream()
                .allMatch(entry -> entry.getKey() != null && entry.getValue() != null
                        && entry.getKey().equals(entry.getValue().uri()));
    }

    /** One kind of fact on the page. */
    public record Group(EolTerm predicate, Integer ownCount, Integer inheritedCount, List<Entry> first)
            implements ValueObject {

        private static final Observer observer = Observer.forClass(Group.class);

        /** A missing list is held as an empty one, and counted at WARN. */
        public Group {
            List<Entry> given = first;
            first = observer.arguments("constructor", i -> i
                    .notNull(given, "first"))
                    .observe(Level.WARN)
                    .whenValid(() -> Collections.unmodifiableList(new ArrayList<>(given)))
                    .otherwise(List::of);
        }

        /** True when every entry states this group's predicate. */
        public boolean entriesStatePredicate() {
            return predicate != null && first.stream()
                    .allMatch(entry -> entry != null && entry.trait() != null
                            && predicate.uri() != null && predicate.uri().equals(entry.trait().predicate()));
        }

        /** True when the page has at least one record of this kind, its own or inherited. */
        boolean hasRecords() {
            return ownCount != null && inheritedCount != null && ownCount + inheritedCount >= 1;
        }

        /** True when the group holds no more entries than it counts. */
        boolean firstWithinCounts() {
            return ownCount != null && inheritedCount != null && first.size() <= ownCount + inheritedCount;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedEntity(predicate, "predicate")
                    .atLeast(ownCount, 0, "ownCount")
                    .atLeast(inheritedCount, 0, "inheritedCount")
                    .isTrue(hasRecords(), "hasRecords")
                    .atMost(first.size(), FIRST_PER_GROUP, "first")
                    .isTrue(firstWithinCounts(), "firstWithinCounts")
                    .valueObjectCollection(first, "first")
                    .isTrue(entriesStatePredicate(), "entriesStatePredicate");
        }
    }

    /** One fact: the record, the page it sits on when that is another page, and its attribution. */
    public record Entry(EolTrait trait, @Nullable EolPageId inheritedFrom, EolAttribution attribution)
            implements ValueObject {

        /** True when the attribution is this record's. */
        boolean attributionIsTrait() {
            return trait != null && attribution != null && trait.name() != null
                    && trait.name().equals(attribution.trait());
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedEntity(trait, "trait")
                    .namedValueOrNull(inheritedFrom, "inheritedFrom")
                    .readModel(attribution, "attribution")
                    .isTrue(attributionIsTrait(), "attributionIsTrait");
        }
    }

    /** True when an entry names another page exactly when its record sits on one, and names that page. */
    public boolean inheritedFromMatchesRecordPage() {
        return page != null && groups.stream()
                .filter(group -> group != null)
                .flatMap(group -> group.first().stream())
                .allMatch(entry -> entry != null && entry.trait() != null && entry.trait().page() != null
                        && (page.equals(entry.trait().page())
                        ? entry.inheritedFrom() == null
                        : entry.trait().page().equals(entry.inheritedFrom())));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .valueObjectCollection(groups, "groups")
                .isTrue(inheritedFromMatchesRecordPage(), "inheritedFromMatchesRecordPage")
                .entries(terms, "terms",
                        (c, uri) -> c.namedValue(uri, "uri"),
                        (c, term) -> c.namedEntity(term, "term"))
                .isTrue(termsKeyedByTheirUri(), "termsKeyedByTheirUri");
    }
}
