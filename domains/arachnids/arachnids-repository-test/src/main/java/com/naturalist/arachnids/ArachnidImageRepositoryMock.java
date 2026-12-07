package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismImage;

import java.util.List;

@MockDomainService
class ArachnidImageRepositoryMock
        extends AbstractTestEntityRepository<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>, ArachnidImageTestEntitySource>
        implements ArachnidRepository.ImageRepository {

    ArachnidImageRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> getByParentName(ArachnidRankName parentName) {
        observer().arguments("getByParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(image -> parentName.equals(image.parentName()))
                .toList();
    }
}
