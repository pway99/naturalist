package com.naturalist.arachnids;

import com.naturalist.data.EntityRepository;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import java.util.List;
import java.util.Set;

class ArachnidRepository {
    protected interface OrderRepository
            extends EntityRepository<ArachnidOrderName, ArachnidOrder> {
    }

    protected interface FamilyRepository
            extends EntityRepository<ArachnidFamilyName, ArachnidFamily> {

        List<ArachnidFamily> getByOrderName(ArachnidOrderName orderName);
    }

    protected interface GenusRepository
            extends EntityRepository<ArachnidGenusName, ArachnidGenus> {

        List<ArachnidGenus> getByFamilyName(ArachnidFamilyName familyName);
    }

    protected interface SpeciesRepository
            extends EntityRepository<ArachnidSpeciesName, ArachnidSpecies> {

        List<ArachnidSpecies> getByGenusName(ArachnidGenusName genusName);

        /** Batched sibling of {@link #getByGenusName} across a set of genera. */
        List<ArachnidSpecies> getByGenusNames(Set<ArachnidGenusName> genusNames);
    }

    protected interface ImageRepository
            extends EntityRepository<ArachnidImageId,
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentName(
                ArachnidRankName parentName);
    }

    protected interface ObservationRepository
            extends EntityRepository<ArachnidObservationId,
            OrganismObservation<ArachnidObservationId, ArachnidRankName>> {
    }
}
