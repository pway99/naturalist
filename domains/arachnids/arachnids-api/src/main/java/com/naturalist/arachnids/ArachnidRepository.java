package com.naturalist.arachnids;

import com.naturalist.data.EntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import java.util.List;
import java.util.Set;

class ArachnidRepository {
    protected interface OrderRepository
            extends EntityRepository<ArachnidOrderName, ArachnidOrder> {

        /** The orders whose EOL page is one of {@code pages}, in one read; a page no order holds is skipped. */
        List<ArachnidOrder> getByEolPages(Set<EolPageId> pages);
    }

    protected interface FamilyRepository
            extends EntityRepository<ArachnidFamilyName, ArachnidFamily> {

        /** The familys whose EOL page is one of {@code pages}, in one read; a page no family holds is skipped. */
        List<ArachnidFamily> getByEolPages(Set<EolPageId> pages);

        List<ArachnidFamily> getByOrderName(ArachnidOrderName orderName);

        /** Batched sibling of {@link #getByOrderName} across a set of orders. */
        List<ArachnidFamily> getByOrderNames(Set<ArachnidOrderName> orderNames);
    }

    protected interface GenusRepository
            extends EntityRepository<ArachnidGenusName, ArachnidGenus> {

        /** The genuss whose EOL page is one of {@code pages}, in one read; a page no genus holds is skipped. */
        List<ArachnidGenus> getByEolPages(Set<EolPageId> pages);

        List<ArachnidGenus> getByFamilyName(ArachnidFamilyName familyName);

        /** Batched sibling of {@link #getByFamilyName} across a set of families. */
        List<ArachnidGenus> getByFamilyNames(Set<ArachnidFamilyName> familyNames);
    }

    protected interface SpeciesRepository
            extends EntityRepository<ArachnidSpeciesName, ArachnidSpecies> {

        /** The speciess whose EOL page is one of {@code pages}, in one read; a page no species holds is skipped. */
        List<ArachnidSpecies> getByEolPages(Set<EolPageId> pages);

        List<ArachnidSpecies> getByGenusName(ArachnidGenusName genusName);

        /** Batched sibling of {@link #getByGenusName} across a set of genera. */
        List<ArachnidSpecies> getByGenusNames(Set<ArachnidGenusName> genusNames);
    }

    protected interface ImageRepository
            extends EntityRepository<ArachnidImageId,
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

        /** Removes the images with {@code ids}, in one statement; an id no image has is skipped. */
        void deleteAll(Set<ArachnidImageId> ids);

        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentName(
                ArachnidRankName parentName);

        /** Batched sibling of {@link #getByParentName} across a set of parents, at any rank. */
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentNames(
                Set<ArachnidRankName> parentNames);
    }

    protected interface ObservationRepository
            extends EntityRepository<ArachnidObservationId,
            OrganismObservation<ArachnidObservationId, ArachnidRankName>> {

        /**
         * Removes the observations with {@code ids} and what hangs off them (candidates), in one transaction; an id no
         * observation has is skipped.
         */
        void deleteAll(Set<ArachnidObservationId> ids);
    }
}
