package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class VertebrateFamilyRepositoryMock
        extends AbstractTestEntityRepository<VertebrateFamilyName, VertebrateFamily, VertebrateFamilyTestEntitySource>
        implements VertebrateRepository.FamilyRepository {

    VertebrateFamilyRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<VertebrateFamily> getByOrderName(VertebrateOrderName orderName) {
        observer().arguments("getByOrderName", i -> i
                .entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> orderName.equals(rank.orderName()))
                .toList();
    }

    @Override
    public List<VertebrateFamily> getByOrderNames(Set<VertebrateOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i
                .entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(rank -> orderNames.contains(rank.orderName()))
                .toList();
    }

    @Override
    public List<VertebrateFamily> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
