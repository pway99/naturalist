package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.InheritedTraitCollection;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The records a page inherits from other pages, read whole: a page inherits a few dozen at most (26 in the June
 * 2026 release). Shared by the page view and the trait query.
 */
@DomainService
class EolInheritedRecords {

    /** Trait records by name; a record with no name sorts last and is handed on. */
    static final Comparator<EolTrait> BY_NAME = Comparator.comparing(trait -> NamedValues.value(trait.name()),
            Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private static final Observer observer = Observer.forClass(EolInheritedRecords.class);

    private final EolTraitRepository.TraitRepository traits;
    private final EolTraitRepository.InheritedTraitRepository links;

    EolInheritedRecords(EolTraitRepository.TraitRepository traits,
                        EolTraitRepository.InheritedTraitRepository links) {
        Objects.requireNonNull(traits, "traits");
        Objects.requireNonNull(links, "links");
        this.traits = traits;
        this.links = links;
    }

    /** The records the page inherits, by name, each once: two selects, one when the page inherits nothing. */
    List<EolTrait> of(EolPageId page) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return ofPages(Set.of(page)).get(page);
    }

    /**
     * The records each page inherits, by name, each once: two selects for all the pages together, one when none
     * inherits anything. Every requested page is in the map, with an empty list when it inherits nothing.
     */
    Map<EolPageId, List<EolTrait>> ofPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("ofPages");
        methodObserver.arguments(i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        for (EolPageId page : pages) {
            methodObserver.arguments(i -> i.namedValue(page, "pages"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, List<EolTrait>> byPage = new LinkedHashMap<>();
        pages.forEach(page -> byPage.put(page, List.of()));
        if (pages.isEmpty()) {
            return byPage;
        }
        Map<EolPageId, Set<EolTraitName>> namesByPage = new LinkedHashMap<>();
        InheritedTraitCollection linked = links.getByPages(pages);
        for (EolPageId page : pages) {
            namesByPage.put(page, linked.forPage(page).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, link) -> i.namedEntity(link, "inheritedTrait")))
                    .map(EolInheritedTrait::trait)
                    .collect(Collectors.toSet()));
        }
        Set<EolTraitName> names = namesByPage.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
        if (names.isEmpty()) {
            return byPage;
        }
        Map<EolTraitName, EolTrait> byName = new HashMap<>();
        traits.getByEntityNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "trait")))
                .forEach(found -> byName.put(found.name(), found));
        namesByPage.forEach((page, pageNames) -> byPage.put(page, pageNames.stream()
                .map(byName::get)
                .filter(Objects::nonNull)
                .sorted(BY_NAME)
                .toList()));
        return byPage;
    }
}
