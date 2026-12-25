package com.naturalist.plants;

import com.naturalist.data.EntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.OrganismFeatureAssignment;

import java.util.List;
import java.util.Optional;
import java.util.Set;

class PlantRepository {
    protected interface SpeciesRepository extends EntityRepository<PlantSpeciesName, PlantSpecies> {

        /** The species whose EOL page is one of {@code pages}, in one read; a page no species holds is skipped. */
        List<PlantSpecies> getByEolPages(Set<EolPageId> pages);

        List<PlantSpecies> getByGenusName(PlantGenusName genusName);

        /** Batched sibling of {@link #getByGenusName} across a set of genera. */
        List<PlantSpecies> getByGenusNames(Set<PlantGenusName> genusNames);
    }

    protected interface OrderRepository
            extends EntityRepository<PlantOrderName, PlantOrder> {

        /** The orders whose EOL page is one of {@code pages}, in one read; a page no order holds is skipped. */
        List<PlantOrder> getByEolPages(Set<EolPageId> pages);
    }

    protected interface FamilyRepository
            extends EntityRepository<PlantFamilyName, PlantFamily> {

        /** The families whose EOL page is one of {@code pages}, in one read; a page no family holds is skipped. */
        List<PlantFamily> getByEolPages(Set<EolPageId> pages);

        List<PlantFamily> getByOrderName(PlantOrderName orderName);
    }

    protected interface GenusRepository
            extends EntityRepository<PlantGenusName, PlantGenus> {

        /** The genera whose EOL page is one of {@code pages}, in one read; a page no genus holds is skipped. */
        List<PlantGenus> getByEolPages(Set<EolPageId> pages);

        List<PlantGenus> getByFamilyName(PlantFamilyName familyName);
    }

    protected interface EcologicalRoleRepository
            extends EntityRepository<PlantEcologicalRoleId, PlantEcologicalRole> {

        /** At most one role record per taxon — uniqueness is on {@code plantName}. */
        Optional<PlantEcologicalRole> getByPlantName(PlantRankName plantName);
    }

    protected interface ImageRepository
            extends EntityRepository<PlantImageId, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> {

        /** Removes the images with {@code ids}, in one statement; an id no image has is skipped. */
        void deleteAll(Set<PlantImageId> ids);

        List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> getByParentName(PlantRankName parentName);

        /** Batched sibling of {@link #getByParentName}: the images attached at any of {@code parentNames}, in one read. */
        List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> getByParentNames(Set<PlantRankName> parentNames);
    }

    protected interface ObservationRepository
            extends EntityRepository<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> {

        /**
         * Removes the observations with {@code ids} and what hangs off them (candidates), in one transaction; an id no
         * observation has is skipped.
         */
        void deleteAll(Set<PlantObservationId> ids);

        List<OrganismObservation<PlantObservationId, PlantRankName>> getByNaturalist(NaturalistName observedBy);

        List<OrganismObservation<PlantObservationId, PlantRankName>> getByNaturalistAndSubjects(
                NaturalistName observedBy, Set<PlantRankName> subjects);
    }

    protected interface FeatureRepository
            extends EntityRepository<PlantFeatureId, PlantFeature> {
    }

    protected interface FeatureAssignmentRepository
            extends EntityRepository<PlantFeatureAssignmentId,
            OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>> {

        List<OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>> getByRankName(PlantRankName rankName);

        List<OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>> getByRankNames(Set<PlantRankName> rankNames);

        List<OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>> getByFeatureId(PlantFeatureId featureId);
    }
}
