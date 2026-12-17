package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class ArachnidFamilyRepositoryMock
        extends AbstractTestEntityRepository<ArachnidFamilyName, ArachnidFamily, ArachnidFamilyTestEntitySource>
        implements ArachnidRepository.FamilyRepository {

    ArachnidFamilyRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ArachnidFamily> getByOrderName(ArachnidOrderName orderName) {
        observer().arguments("getByOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> orderName.equals(f.orderName()))
                .toList();
    }

    @Override
    public List<ArachnidFamily> getByOrderNames(Set<ArachnidOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> orderNames.contains(f.orderName()))
                .toList();
    }

    @Override
    public List<ArachnidFamily> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
