package com.naturalist.vertebrates;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismImage;

import java.util.List;
import java.util.Set;

@MockDomainService
class VertebrateImageRepositoryMock
        extends AbstractTestEntityRepository<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>, VertebrateImageTestEntitySource>
        implements VertebrateRepository.ImageRepository {

    VertebrateImageRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentName(VertebrateRankName parentName) {
        observer().arguments("getByParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(image -> parentName.equals(image.parentName()))
                .toList();
    }

    @Override
    public List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentNames(
            Set<VertebrateRankName> parentNames) {
        observer().arguments("getByParentNames", i -> i.observableCollection(parentNames, "parentNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(image -> image.parentName() != null && parentNames.contains(image.parentName()))
                .toList();
    }

    @Override
    public void deleteAll(Set<VertebrateImageId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.copyOf(ids));
    }
}
