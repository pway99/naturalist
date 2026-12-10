package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Comparator;
import java.util.List;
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
        Set<EolTraitName> names = links.getByPage(page).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "inheritedTrait")))
                .map(EolInheritedTrait::trait)
                .collect(Collectors.toSet());
        if (names.isEmpty()) {
            return List.of();
        }
        return traits.getByEntityNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "trait")))
                .sorted(BY_NAME)
                .toList();
    }
}
