package com.naturalist.vertebrates;

import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.OrganismImage;
import com.naturalist.data.EntityRepository;

import java.util.List;
import java.util.Set;

class VertebrateRepository {

    protected interface OrderRepository extends EntityRepository<VertebrateOrderName, VertebrateOrder> {

        /** The orders of one group. */
        List<VertebrateOrder> getByGroup(VertebrateGroup group);
    }

    protected interface FamilyRepository extends EntityRepository<VertebrateFamilyName, VertebrateFamily> {

        List<VertebrateFamily> getByOrderName(VertebrateOrderName orderName);

        /** Batched sibling of {@link #getByOrderName} across a set. */
        List<VertebrateFamily> getByOrderNames(Set<VertebrateOrderName> orderNames);
    }

    protected interface GenusRepository extends EntityRepository<VertebrateGenusName, VertebrateGenus> {

        List<VertebrateGenus> getByFamilyName(VertebrateFamilyName familyName);

        /** Batched sibling of {@link #getByFamilyName} across a set. */
        List<VertebrateGenus> getByFamilyNames(Set<VertebrateFamilyName> familyNames);
    }

    protected interface SpeciesRepository extends EntityRepository<VertebrateSpeciesName, VertebrateSpecies> {

        List<VertebrateSpecies> getByGenusName(VertebrateGenusName genusName);

        /** Batched sibling of {@link #getByGenusName} across a set. */
        List<VertebrateSpecies> getByGenusNames(Set<VertebrateGenusName> genusNames);
    }

    protected interface DietRepository extends EntityRepository<VertebrateDietId, VertebrateDiet> {

        /** The facts recorded for each of {@code subjects} itself, in one read; a rank with none is skipped. */
        List<VertebrateDiet> getBySubjects(Set<VertebrateRankName> subjects);
    }

    protected interface ActivityRepository extends EntityRepository<VertebrateActivityId, VertebrateActivity> {

        /** The facts recorded for each of {@code subjects} itself, in one read; a rank with none is skipped. */
        List<VertebrateActivity> getBySubjects(Set<VertebrateRankName> subjects);
    }

    protected interface ImageRepository
            extends EntityRepository<VertebrateImageId,
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

        /** Removes the images with {@code ids}, in one statement; an id no image has is skipped. */
        void deleteAll(Set<VertebrateImageId> ids);

        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentName(
                VertebrateRankName parentName);

        /** Batched sibling of {@link #getByParentName} across a set of parents, at any rank. */
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentNames(
                Set<VertebrateRankName> parentNames);
    }

    protected interface ObservationRepository
            extends EntityRepository<VertebrateObservationId,
            OrganismObservation<VertebrateObservationId, VertebrateRankName>> {

        /**
         * Removes the observations with {@code ids} and what hangs off them (candidates), in one transaction; an id no
         * observation has is skipped.
         */
        void deleteAll(Set<VertebrateObservationId> ids);
    }
}
