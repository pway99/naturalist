package com.naturalist.vertebrates;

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
}
