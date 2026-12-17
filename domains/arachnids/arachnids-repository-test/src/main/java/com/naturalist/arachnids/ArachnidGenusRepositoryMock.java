package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class ArachnidGenusRepositoryMock
        extends AbstractTestEntityRepository<ArachnidGenusName, ArachnidGenus, ArachnidGenusTestEntitySource>
        implements ArachnidRepository.GenusRepository {

    ArachnidGenusRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ArachnidGenus> getByFamilyName(ArachnidFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> familyName.equals(g.familyName()))
                .toList();
    }

    @Override
    public List<ArachnidGenus> getByFamilyNames(Set<ArachnidFamilyName> familyNames) {
        observer().arguments("getByFamilyNames", i -> i.entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> familyNames.contains(g.familyName()))
                .toList();
    }

    @Override
    public List<ArachnidGenus> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
