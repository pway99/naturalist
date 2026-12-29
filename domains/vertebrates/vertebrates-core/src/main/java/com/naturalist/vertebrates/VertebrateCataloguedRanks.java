package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

/**
 * Whether the catalogue holds a record for a vertebrate rank at its own rank (one select): what
 * {@link VertebratePhotoCommandImpl} asks before it puts a photo on a page.
 */
@DomainService
class VertebrateCataloguedRanks {

    private static final Observer observer = Observer.forClass(VertebrateCataloguedRanks.class);
    private final VertebrateQuery.SpeciesQuery speciesQuery;
    private final VertebrateQuery.GenusQuery genusQuery;
    private final VertebrateQuery.FamilyQuery familyQuery;
    private final VertebrateQuery.OrderQuery orderQuery;

    VertebrateCataloguedRanks(VertebrateQuery.SpeciesQuery speciesQuery, VertebrateQuery.GenusQuery genusQuery,
                              VertebrateQuery.FamilyQuery familyQuery, VertebrateQuery.OrderQuery orderQuery) {
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
    }

    boolean holds(VertebrateRankName subject) {
        observer.arguments("holds", i -> i
                .identifier(subject, "subject"))
                .throwWhenInvalid();
        return switch (subject) {
            case VertebrateSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case VertebrateGenusName genus -> genusQuery.getByName(genus).isPresent();
            case VertebrateFamilyName family -> familyQuery.getByName(family).isPresent();
            case VertebrateOrderName order -> orderQuery.getByName(order).isPresent();
        };
    }
}
