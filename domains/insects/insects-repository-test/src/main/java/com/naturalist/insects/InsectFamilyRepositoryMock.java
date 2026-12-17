package com.naturalist.insects;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class InsectFamilyRepositoryMock
        extends AbstractTestEntityRepository<InsectFamilyName, InsectFamilyInfo, InsectFamilyTestEntitySource>
        implements InsectRepository.FamilyRepository {

    InsectFamilyRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<InsectFamilyInfo> getByOrderName(InsectOrderName orderName) {
        observer().arguments("getByOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> orderName.equals(f.orderName()))
                .toList();
    }

    @Override
    public List<InsectFamilyInfo> getByOrderNames(Set<InsectOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> f.orderName() != null && orderNames.contains(f.orderName()))
                .toList();
    }

    @Override
    public List<InsectFamilyInfo> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
