package com.naturalist.insects;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class InsectSpeciesRepositoryMock
        extends AbstractTestEntityRepository<InsectSpeciesName, InsectSpeciesInfo, InsectSpeciesTestEntitySource>
        implements InsectRepository.SpeciesRepository {

    InsectSpeciesRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<InsectSpeciesInfo> getByGenusName(InsectGenusName genusName) {
        observer().arguments("getByGenusName", i -> i.entityName(genusName, "genusName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(s -> genusName.equals(s.genusName()))
                .toList();
    }

    @Override
    public List<InsectSpeciesInfo> getByGenusNames(Set<InsectGenusName> genusNames) {
        observer().arguments("getByGenusNames", i -> i.entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(s -> s.genusName() != null && genusNames.contains(s.genusName()))
                .toList();
    }

    @Override
    public List<InsectSpeciesInfo> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
