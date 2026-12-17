package com.naturalist.plants;

import com.naturalist.data.AbstractTestEntityRepository;
import java.util.Set;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;

@MockDomainService
class PlantGenusRepositoryMock
        extends AbstractTestEntityRepository<PlantGenusName, PlantGenus, PlantGenusTestEntitySource>
        implements PlantRepository.GenusRepository {

    PlantGenusRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<PlantGenus> getByFamilyName(PlantFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> familyName.equals(g.familyName()))
                .toList();
    }

    @Override
    public List<PlantGenus> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
