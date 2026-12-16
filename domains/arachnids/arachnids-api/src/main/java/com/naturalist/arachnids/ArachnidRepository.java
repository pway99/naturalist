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

        /** Batched sibling of {@link #getByOrderName} across a set of orders. */
        List<ArachnidFamily> getByOrderNames(Set<ArachnidOrderName> orderNames);
    }

    protected interface GenusRepository
            extends EntityRepository<ArachnidGenusName, ArachnidGenus> {

        List<ArachnidGenus> getByFamilyName(ArachnidFamilyName familyName);

        /** Batched sibling of {@link #getByFamilyName} across a set of families. */
        List<ArachnidGenus> getByFamilyNames(Set<ArachnidFamilyName> familyNames);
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

        /** Removes the image with {@code id}; an id no image has is a no-op. */
        void delete(ArachnidImageId id);

        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentName(
                ArachnidRankName parentName);

        /** Batched sibling of {@link #getByParentName} across a set of parents, at any rank. */
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentNames(
                Set<ArachnidRankName> parentNames);
    }

    protected interface ObservationRepository
            extends EntityRepository<ArachnidObservationId,
            OrganismObservation<ArachnidObservationId, ArachnidRankName>> {

        /** Removes the observation with {@code id}; an id no observation has is a no-op. */
        void delete(ArachnidObservationId id);
    }
}
