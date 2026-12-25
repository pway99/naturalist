package com.naturalist.plants;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismImage;

import java.util.List;
import java.util.Set;

@MockDomainService
class PlantImageRepositoryMock
        extends AbstractTestEntityRepository<PlantImageId, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>, PlantImageTestEntitySource>
        implements PlantRepository.ImageRepository {

    PlantImageRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> getByParentName(PlantRankName parentName) {
        observer().arguments("getByParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(image -> parentName.equals(image.parentName()))
                .toList();
    }

    @Override
    public List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> getByParentNames(Set<PlantRankName> parentNames) {
        observer().arguments("getByParentNames", i -> i.observableCollection(parentNames, "parentNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(image -> image.parentName() != null && parentNames.contains(image.parentName()))
                .toList();
    }

    @Override
    public void deleteAll(Set<PlantImageId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.copyOf(ids));
    }
}
