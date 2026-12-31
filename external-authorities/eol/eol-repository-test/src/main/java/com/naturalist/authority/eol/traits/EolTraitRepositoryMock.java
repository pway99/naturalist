package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolMockPaging;
import com.naturalist.authority.eol.traits.EolPartner.Side;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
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
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
    }

    @Override
    public PartnerCollection partners(EolPartnerSearch search) {
        observer().arguments("partners", i -> i
                .criteria(search, "search"))
                .throwWhenInvalid();
        if (search.predicates().isEmpty()) return PartnerCollection.empty();
        // one pass over the records, as the one select it stands for; a record of the page about itself has both sides
        Map<EolMockPartners.Group, List<EolTrait>> found = new HashMap<>();
        testEntitySource().entityStream()
                .filter(trait -> search.predicates().contains(trait.predicate()))
                .sorted(BY_NAME)
                .forEach(trait -> {
                    if (trait.value() instanceof EolTraitValue.PageValue(EolPageId named)) {
                        if (search.page().equals(trait.page())) {
                            found.computeIfAbsent(new EolMockPartners.Group(Side.SUBJECT, trait.predicate(), named),
                                    group -> new ArrayList<>()).add(trait);
                        }
                        if (search.page().equals(named)) {
                            found.computeIfAbsent(new EolMockPartners.Group(Side.OBJECT, trait.predicate(), trait.page()),
                                    group -> new ArrayList<>()).add(trait);
                        }
                    }
                });
        Map<String, Integer> taken = new HashMap<>();
        return PartnerCollection.of(found.entrySet().stream()
                .map(entry -> EolMockPartners.partner(entry.getKey(), entry.getValue(), search.sources()))
                .sorted(EolMockPartners.IN_ORDER)
                .filter(partner -> taken.merge(partner.side() + " " + NamedValues.value(partner.predicate()), 1, Integer::sum)
                        <= EolTraitQuery.TraitQuery.PARTNERS_PER_PREDICATE)
                .toList());
    }

    @Override
    public Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request) {
        observer().arguments("getByPageAndPredicate", i -> i
                .namedValue(page, "page")
                .namedValue(predicate, "predicate")
                .criteria(request, "request"))
                .throwWhenInvalid();
        List<EolTrait> traits = testEntitySource().entityStream()
                .filter(trait -> page.equals(trait.page()) && predicate.equals(trait.predicate()))
                .sorted(BY_NAME)
                .toList();
        return EolMockPaging.pageOf(traits, request);
    }
}
