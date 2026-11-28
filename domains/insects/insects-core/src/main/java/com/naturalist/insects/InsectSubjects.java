package com.naturalist.insects;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;

/**
 * Reads the catalog record a sighting or photo subject names, at its own rank: one select, before the
 * command writes anything. A subspecies has no catalog record, so it is never found.
 */
@DomainService
class InsectSubjects {

    private static final Observer observer = Observer.forClass(InsectSubjects.class);
    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;
    private final InsectQuery.OrderQuery orderQuery;

    InsectSubjects(InsectQuery.SpeciesQuery speciesQuery, InsectQuery.GenusQuery genusQuery,
                   InsectQuery.FamilyQuery familyQuery, InsectQuery.OrderQuery orderQuery) {
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(orderQuery, "orderQuery");
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
    }

    /** The subject's catalog record, read unobserved for the caller to judge; empty when it is not catalogued. */
    Optional<? extends NamedEntity<?>> find(InsectRankName subject) {
        observer.arguments("find", i -> i
                .identifier(subject, "subject"))
                .throwWhenInvalid();
        return switch (subject) {
            case InsectSpeciesName species -> speciesQuery.getByName(species);
            case InsectGenusName genus -> genusQuery.getByName(genus);
            case InsectFamilyName family -> familyQuery.getByName(family);
            case InsectOrderName order -> orderQuery.getByName(order);
            case InsectSubspeciesName subspecies -> Optional.empty();
        };
    }
}
