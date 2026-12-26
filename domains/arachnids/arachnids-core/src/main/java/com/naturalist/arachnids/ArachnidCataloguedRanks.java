package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

/**
 * Whether the catalogue holds a record for an arachnid rank at its own rank (one select): what
 * {@link ArachnidPhotoCommandImpl} asks before it puts a photo on a page, and {@link ArachnidRankPhotoKeeper#holds} answers.
 */
@DomainService
class ArachnidCataloguedRanks {

    private static final Observer observer = Observer.forClass(ArachnidCataloguedRanks.class);
    private final ArachnidQuery.SpeciesQuery speciesQuery;
    private final ArachnidQuery.GenusQuery genusQuery;
    private final ArachnidQuery.FamilyQuery familyQuery;
    private final ArachnidQuery.OrderQuery orderQuery;

    ArachnidCataloguedRanks(ArachnidQuery.SpeciesQuery speciesQuery, ArachnidQuery.GenusQuery genusQuery,
                            ArachnidQuery.FamilyQuery familyQuery, ArachnidQuery.OrderQuery orderQuery) {
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
    }

    boolean holds(ArachnidRankName subject) {
        observer.arguments("holds", i -> i
                .identifier(subject, "subject"))
                .throwWhenInvalid();
        return switch (subject) {
            case ArachnidSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case ArachnidGenusName genus -> genusQuery.getByName(genus).isPresent();
            case ArachnidFamilyName family -> familyQuery.getByName(family).isPresent();
            case ArachnidOrderName order -> orderQuery.getByName(order).isPresent();
        };
    }
}
