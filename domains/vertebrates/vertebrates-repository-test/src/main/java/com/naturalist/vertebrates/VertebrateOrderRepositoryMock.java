package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import java.util.Set;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;

@MockDomainService
class VertebrateOrderRepositoryMock
        extends AbstractTestEntityRepository<VertebrateOrderName, VertebrateOrder, VertebrateOrderTestEntitySource>
        implements VertebrateRepository.OrderRepository {

    VertebrateOrderRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<VertebrateOrder> getByGroup(VertebrateGroup group) {
        observer().arguments("getByGroup", i -> i
                .notNull(group, "group"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(order -> group == order.group())
                .toList();
    }

    @Override
    public List<VertebrateOrder> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
