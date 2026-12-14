package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Resolves the references a participant carries against the {@link Catalog} and answers which of them it does
 * not know, so a command can refuse an uncatalogued participant before it writes anything. An entry copies
 * nothing from the catalogue (domain rule): only existence is asked.
 */
@DomainService
class EcologyParticipants {

    private static final Observer observer = Observer.forClass(EcologyParticipants.class);
    private final Catalog catalog;

    EcologyParticipants(Catalog catalog) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    /**
     * The references the catalogue does not hold, in the order given; empty when every one is catalogued. A
     * reference counts as held when the catalogue resolves its slug to that same reference, so the right slug
     * in the wrong domain is unknown.
     */
    Set<EntityRef> unknown(Set<EntityRef> subjects) {
        observer.arguments("unknown", i -> i
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        Set<EntityRef> missing = new LinkedHashSet<>();
        for (EntityRef subject : subjects) {
            if (!catalog.findBySlug(subject.displayLabel()).map(subject::equals).orElse(false)) {
                missing.add(subject);
            }
        }
        return missing;
    }
}
