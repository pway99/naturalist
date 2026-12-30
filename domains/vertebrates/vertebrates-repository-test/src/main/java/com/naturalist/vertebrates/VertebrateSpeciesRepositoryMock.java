package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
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

    @Override
    public List<VertebrateSpecies> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
