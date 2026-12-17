package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolMockPaging;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@MockDomainService
class EolTraitRepositoryMock
        extends AbstractTestEntityRepository<EolTraitName, EolTrait, EolTraitTestEntitySource>
        implements EolTraitRepository.TraitRepository {

    private static final Comparator<EolTrait> BY_NAME = Comparator.comparing(trait -> NamedValues.value(trait.name()),
            Comparator.nullsLast(Comparator.<String>naturalOrder()));

    EolTraitRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public Map<EolTermUri, Integer> getPredicateCounts(EolPageId page) {
        observer().arguments("getPredicateCounts", i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        Map<EolTermUri, Integer> counts = new LinkedHashMap<>();
        testEntitySource().entityStream()
                .filter(trait -> page.equals(trait.page()))
                .forEach(trait -> counts.merge(trait.predicate(), 1, Integer::sum));
        return counts;
    }

    @Override
    public List<EolTrait> getFirstPerPredicate(EolPageId page, Integer perPredicate) {
        observer().arguments("getFirstPerPredicate", i -> i
                .namedValue(page, "page")
                .atLeast(perPredicate, 1, "perPredicate"))
                .throwWhenInvalid();
        // A record with no predicate URI is handed on, last, for its consumer to observe.
        Map<String, List<EolTrait>> byPredicate = new TreeMap<>(Comparator.nullsLast(Comparator.<String>naturalOrder()));
        testEntitySource().entityStream()
                .filter(trait -> page.equals(trait.page()))
                .sorted(BY_NAME)
                .forEach(trait -> byPredicate.computeIfAbsent(NamedValues.value(trait.predicate()), uri -> new ArrayList<>())
                        .add(trait));
        List<EolTrait> first = new ArrayList<>();
        for (List<EolTrait> traits : byPredicate.values()) {
            first.addAll(traits.subList(0, Math.min(perPredicate, traits.size())));
        }
        return first;
    }

    @Override
    public Map<EolPageId, Map<EolTermUri, Integer>> getPredicateCountsByPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer().forMethod("getPredicateCountsByPages");
        checkPages(methodObserver, pages);
        Map<EolPageId, Map<EolTermUri, Integer>> counts = new LinkedHashMap<>();
        pages.forEach(page -> counts.put(page, new LinkedHashMap<>()));
        testEntitySource().entityStream()
                .filter(trait -> pages.contains(trait.page()))
                .forEach(trait -> counts.get(trait.page()).merge(trait.predicate(), 1, Integer::sum));
        return counts;
    }

    @Override
    public TraitCollection getFirstPerPredicateByPages(Set<EolPageId> pages, Integer perPredicate) {
        MethodObserver methodObserver = observer().forMethod("getFirstPerPredicateByPages");
        checkPages(methodObserver, pages);
        methodObserver.arguments(i -> i
                .atLeast(perPredicate, 1, "perPredicate"))
                .throwWhenInvalid();
        // one pass over the records, as the one select it stands for: by page, then predicate, then trait name
        // (a record with no predicate URI is handed on, last, for its consumer to observe)
        Comparator<String> nullsLast = Comparator.nullsLast(Comparator.<String>naturalOrder());
        Map<String, Integer> taken = new HashMap<>();
        return TraitCollection.of(testEntitySource().entityStream()
                .filter(trait -> pages.contains(trait.page()))
                .sorted(Comparator.<EolTrait, String>comparing(trait -> NamedValues.value(trait.page()))
                        .thenComparing(trait -> NamedValues.value(trait.predicate()), nullsLast)
                        .thenComparing(BY_NAME))
                .filter(trait -> taken.merge(NamedValues.value(trait.page()) + " " + NamedValues.value(trait.predicate()),
                        1, Integer::sum) <= perPredicate)
                .toList());
    }

    private static void checkPages(MethodObserver methodObserver, Set<EolPageId> pages) {
        methodObserver.arguments(i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        for (EolPageId page : pages) {
            methodObserver.arguments(i -> i.namedValue(page, "pages"))
                    .throwWhenInvalid();
        }
    }

    @Override
    public Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request) {
        observer().arguments("getByPageAndPredicate", i -> i
                .namedValue(page, "page")
                .namedValue(predicate, "predicate")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<EolTrait> traits = testEntitySource().entityStream()
                .filter(trait -> page.equals(trait.page()) && predicate.equals(trait.predicate()))
                .sorted(BY_NAME)
                .toList();
        return EolMockPaging.pageOf(traits, request);
    }
}
