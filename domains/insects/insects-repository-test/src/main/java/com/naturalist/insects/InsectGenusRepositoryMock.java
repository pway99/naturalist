package com.naturalist.insects;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class InsectGenusRepositoryMock
        extends AbstractTestEntityRepository<InsectGenusName, InsectGenusInfo, InsectGenusTestEntitySource>
        implements InsectRepository.GenusRepository {

    InsectGenusRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<InsectGenusInfo> getByFamilyName(InsectFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> familyName.equals(g.familyName()))
                .toList();
    }

    @Override
    public List<InsectGenusInfo> getByFamilyNames(Set<InsectFamilyName> familyNames) {
        observer().arguments("getByFamilyNames", i -> i.entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> g.familyName() != null && familyNames.contains(g.familyName()))
                .toList();
    }

    @Override
    public List<InsectGenusInfo> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
