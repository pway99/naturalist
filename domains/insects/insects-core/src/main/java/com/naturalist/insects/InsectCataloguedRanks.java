package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

/**
 * Whether the catalogue holds a record for an insect rank at its own rank (one select): what
 * {@link InsectPhotoCommandImpl} asks before it puts a photo on a page, and {@link InsectRankPhotoKeeper#holds} answers.
 * A subspecies never has one.
 */
@DomainService
class InsectCataloguedRanks {

    private static final Observer observer = Observer.forClass(InsectCataloguedRanks.class);
    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;
    private final InsectQuery.OrderQuery orderQuery;

    InsectCataloguedRanks(InsectQuery.SpeciesQuery speciesQuery, InsectQuery.GenusQuery genusQuery,
                          InsectQuery.FamilyQuery familyQuery, InsectQuery.OrderQuery orderQuery) {
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
    }

    boolean holds(InsectRankName subject) {
        observer.arguments("holds", i -> i
                .identifier(subject, "subject"))
                .throwWhenInvalid();
        return switch (subject) {
            case InsectSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case InsectGenusName genus -> genusQuery.getByName(genus).isPresent();
            case InsectFamilyName family -> familyQuery.getByName(family).isPresent();
            case InsectOrderName order -> orderQuery.getByName(order).isPresent();
            case InsectSubspeciesName subspecies -> false;
        };
    }
}
