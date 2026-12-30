package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class VertebrateGenusRepositoryMock
        extends AbstractTestEntityRepository<VertebrateGenusName, VertebrateGenus, VertebrateGenusTestEntitySource>
        implements VertebrateRepository.GenusRepository {

    VertebrateGenusRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<VertebrateGenus> getByFamilyName(VertebrateFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i
                .entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> familyName.equals(rank.familyName()))
                .toList();
    }

    @Override
    public List<VertebrateGenus> getByFamilyNames(Set<VertebrateFamilyName> familyNames) {
        observer().arguments("getByFamilyNames", i -> i
                .entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> familyNames.contains(rank.familyName()))
                .toList();
    }

    @Override
    public List<VertebrateGenus> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
