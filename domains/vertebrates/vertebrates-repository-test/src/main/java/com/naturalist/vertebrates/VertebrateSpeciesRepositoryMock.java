package com.naturalist.vertebrates;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class VertebrateSpeciesRepositoryMock
        extends AbstractTestEntityRepository<VertebrateSpeciesName, VertebrateSpecies, VertebrateSpeciesTestEntitySource>
        implements VertebrateRepository.SpeciesRepository {

    VertebrateSpeciesRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<VertebrateSpecies> getByGenusName(VertebrateGenusName genusName) {
        observer().arguments("getByGenusName", i -> i
                .entityName(genusName, "genusName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> genusName.equals(rank.genusName()))
                .toList();
    }

    @Override
    public List<VertebrateSpecies> getByGenusNames(Set<VertebrateGenusName> genusNames) {
        observer().arguments("getByGenusNames", i -> i
                .entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> genusNames.contains(rank.genusName()))
                .toList();
    }
}
