package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

/**
 * Whether the catalogue holds a record for a plant rank at its own rank (one select): what
 * {@link PlantPhotoCommandImpl} asks before it puts a photo on a page, and {@link PlantRankPhotoKeeper#holds} answers.
 */
@DomainService
class PlantCataloguedRanks {

    private static final Observer observer = Observer.forClass(PlantCataloguedRanks.class);
    private final PlantQuery.SpeciesQuery speciesQuery;
    private final PlantQuery.GenusQuery genusQuery;
    private final PlantQuery.FamilyQuery familyQuery;
    private final PlantQuery.OrderQuery orderQuery;

    PlantCataloguedRanks(PlantQuery.SpeciesQuery speciesQuery, PlantQuery.GenusQuery genusQuery,
                         PlantQuery.FamilyQuery familyQuery, PlantQuery.OrderQuery orderQuery) {
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
    }

    boolean holds(PlantRankName subject) {
        observer.arguments("holds", i -> i
                .identifier(subject, "subject"))
                .throwWhenInvalid();
        return switch (subject) {
            case PlantSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case PlantGenusName genus -> genusQuery.getByName(genus).isPresent();
            case PlantFamilyName family -> familyQuery.getByName(family).isPresent();
            case PlantOrderName order -> orderQuery.getByName(order).isPresent();
        };
    }
}
