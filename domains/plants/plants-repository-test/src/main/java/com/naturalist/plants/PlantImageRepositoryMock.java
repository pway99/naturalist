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
    public void delete(PlantImageId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }
}
