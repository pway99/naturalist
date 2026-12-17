package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PageTraitsCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Composes the facts of one page or many in a fixed number of selects, however many pages and facts there are: the page's counts per predicate,
 * its inherited links and their records, the first few own records of each predicate, the predicates' terms, and
 * the shown records' resources and metadata.
 */
@DomainService
class EolPageTraitsQueryImpl implements EolTraitQuery.PageTraitsQuery {

    private static final Observer observer = Observer.forClass(EolPageTraitsQueryImpl.class);

    /** Most facts first, then by the predicate's label (unlabelled last), then by its URI. */
    private static final Comparator<EolPageTraits.Group> GROUP_ORDER = Comparator
            .comparing((EolPageTraits.Group group) -> group.ownCount() + group.inheritedCount(), Comparator.reverseOrder())
            .thenComparing(group -> group.predicate().label(), Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(group -> NamedValues.value(group.predicate().uri()));

    private final EolTraitRepository.TraitRepository traits;
    private final EolTraitRepository.TermRepository terms;
    private final EolInheritedRecords inherited;
    private final EolTraitAttributions attributions;

    EolPageTraitsQueryImpl(EolTraitRepository.TraitRepository traits, EolTraitRepository.TermRepository terms,
                           EolInheritedRecords inherited, EolTraitAttributions attributions) {
        Objects.requireNonNull(traits, "traits");
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(inherited, "inherited");
        Objects.requireNonNull(attributions, "attributions");
        this.traits = traits;
        this.terms = terms;
        this.inherited = inherited;
        this.attributions = attributions;
    }

    @Override
    public Optional<EolPageTraits> forPage(EolPageId page) {
        MethodObserver methodObserver = observer.forMethod("forPage");
        methodObserver.arguments(i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return forPages(Set.of(page)).forPage(page);
    }

    @Override
    public PageTraitsCollection forPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("forPages");
        methodObserver.arguments(i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        for (EolPageId page : pages) {
            methodObserver.arguments(i -> i.namedValue(page, "pages"))
                    .throwWhenInvalid();
        }
        List<EolPageTraits> views = new ArrayList<>();
        if (pages.isEmpty()) {
            return PageTraitsCollection.empty();
        }
        Map<EolPageId, Map<EolTermUri, Integer>> ownCountsByPage = new LinkedHashMap<>();
        traits.getPredicateCountsByPages(pages).forEach((page, found) -> {
            Map<EolTermUri, Integer> ownCounts = new LinkedHashMap<>();
            for (Map.Entry<EolTermUri, Integer> counted : found.entrySet()) {
                // a count row that cannot name a term is left out
                if (methodObserver.state(i -> i
                        .namedValue(counted.getKey(), "predicate")
                        .atLeast(counted.getValue(), 1, "records"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                ownCounts.put(counted.getKey(), counted.getValue());
            }
            ownCountsByPage.put(page, ownCounts);
        });
        Map<EolPageId, List<EolTrait>> inheritedByPage = inherited.ofPages(pages);
        Set<EolPageId> withOwn = ownCountsByPage.entrySet().stream()
                .filter(counted -> !counted.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        TraitCollection ownFirst = withOwn.isEmpty()
                ? TraitCollection.empty()
                : traits.getFirstPerPredicateByPages(withOwn, EolPageTraits.FIRST_PER_GROUP);

        // what each page with any fact shows, by predicate
        Map<EolPageId, Map<EolTermUri, List<EolTrait>>> shownByPage = new LinkedHashMap<>();
        Map<EolPageId, Map<EolTermUri, List<EolTrait>>> inheritedByPredicateByPage = new LinkedHashMap<>();
        Map<EolPageId, Set<EolTermUri>> predicatesByPage = new LinkedHashMap<>();
        for (EolPageId page : pages) {
            Map<EolTermUri, Integer> ownCounts = ownCountsByPage.getOrDefault(page, Map.of());
            List<EolTrait> inheritedRecords = inheritedByPage.getOrDefault(page, List.of());
            if (ownCounts.isEmpty() && inheritedRecords.isEmpty()) {
                continue;
            }
            List<EolTrait> ownFirstOfPage = ownFirst.forPage(page).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "trait")))
                    .toList();
            Map<EolTermUri, List<EolTrait>> ownByPredicate = byPredicate(methodObserver, ownFirstOfPage);
            Map<EolTermUri, List<EolTrait>> inheritedByPredicate = byPredicate(methodObserver, inheritedRecords);
            Set<EolTermUri> predicates = new LinkedHashSet<>(ownCounts.keySet());
            predicates.addAll(inheritedByPredicate.keySet());

            Map<EolTermUri, List<EolTrait>> shown = new LinkedHashMap<>();
            for (EolTermUri predicate : predicates) {
                List<EolTrait> first = new ArrayList<>(ownByPredicate.getOrDefault(predicate, List.of()));
                for (EolTrait trait : inheritedByPredicate.getOrDefault(predicate, List.of())) {
                    if (first.size() >= EolPageTraits.FIRST_PER_GROUP) {
                        break;
                    }
                    first.add(trait);
                }
                shown.put(predicate, first);
            }
            shownByPage.put(page, shown);
            inheritedByPredicateByPage.put(page, inheritedByPredicate);
            predicatesByPage.put(page, predicates);
        }
        if (shownByPage.isEmpty()) {
            return PageTraitsCollection.empty();
        }

        // one read of every term the pages show: the predicates, and what the shown records use beside them
        Set<EolTermUri> used = new LinkedHashSet<>();
        predicatesByPage.values().forEach(used::addAll);
        List<EolTrait> allShown = shownByPage.values().stream()
                .flatMap(shown -> shown.values().stream())
                .flatMap(List::stream)
                .toList();
        allShown.forEach(trait -> used.addAll(trait.termsUsed()));
        Map<EolTermUri, EolTerm> termsByUri = terms.getByEntityNameSet(used.stream()
                .map(EolTermName::forUri).collect(Collectors.toSet())).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "term")))
                .collect(Collectors.toMap(EolTerm::uri, Function.identity(), (one, other) -> one));
        Map<EolTraitName, EolAttribution> attributed = attributions.of(allShown);

        for (EolPageId page : pages) {
            if (!shownByPage.containsKey(page)) {
                continue;
            }
            Map<EolTermUri, List<EolTrait>> shown = shownByPage.get(page);
            Map<EolTermUri, List<EolTrait>> inheritedByPredicate = inheritedByPredicateByPage.get(page);
            Map<EolTermUri, Integer> ownCounts = ownCountsByPage.getOrDefault(page, Map.of());
            List<EolPageTraits.Group> groups = new ArrayList<>();
            for (EolTermUri predicate : predicatesByPage.get(page)) {
                EolTerm term = termsByUri.get(predicate);
                // a predicate with no stored term is our own data out of step (storage holds the foreign key)
                if (methodObserver.state(i -> i.notNull(term, "predicateTermFound"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                List<EolPageTraits.Entry> entries = new ArrayList<>();
                for (EolTrait trait : shown.get(predicate)) {
                    EolAttribution attribution = attributed.get(trait.name());
                    // EolTraitAttributions counted why a record has none
                    if (!methodObserver.state(i -> i.notNull(attribution, "attributionFound"))
                            .observe(Level.WARN)
                            .isNotValid()) {
                        entries.add(new EolPageTraits.Entry(trait, page.equals(trait.page()) ? null : trait.page(),
                                attribution));
                    }
                }
                groups.add(new EolPageTraits.Group(term, ownCounts.getOrDefault(predicate, 0),
                        inheritedByPredicate.getOrDefault(predicate, List.of()).size(), entries));
            }
            groups.sort(GROUP_ORDER);
            Map<EolTermUri, EolTerm> usedTerms = new LinkedHashMap<>(termsByUri);
            usedTerms.keySet().retainAll(groups.stream()
                    .flatMap(group -> group.first().stream())
                    .flatMap(entry -> entry.trait().termsUsed().stream())
                    .collect(Collectors.toSet()));
            EolPageTraits view = new EolPageTraits(page, groups, usedTerms);
            // handed on as composed; its consumer decides
            methodObserver.state(i -> i.readModel(view, "pageTraits"))
                    .observe(Level.WARN);
            views.add(view);
        }
        return PageTraitsCollection.of(views);
    }

    /** The records by predicate, in their order; a guard leaves out (and counts) one with no predicate. */
    private static Map<EolTermUri, List<EolTrait>> byPredicate(MethodObserver methodObserver, List<EolTrait> traits) {
        Map<EolTermUri, List<EolTrait>> byPredicate = new LinkedHashMap<>();
        for (EolTrait trait : traits) {
            if (!methodObserver.state(i -> i.notNull(trait.predicate(), "predicate"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                byPredicate.computeIfAbsent(trait.predicate(), predicate -> new ArrayList<>()).add(trait);
            }
        }
        return byPredicate;
    }
}
