package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.OrderCollection;

import java.util.Set;

@DomainService
class VertebrateOrderQueryImpl
        extends AbstractEntityQuery<VertebrateOrderName, VertebrateOrder, OrderCollection, VertebrateRepository.OrderRepository>
        implements VertebrateQuery.OrderQuery {

    VertebrateOrderQueryImpl(VertebrateRepository.OrderRepository repository) {
        super(repository);
    }

    @Override
    public OrderCollection findByNameSet(Set<VertebrateOrderName> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return OrderCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public OrderCollection forGroup(VertebrateGroup group) {
        observer().arguments("forGroup", i -> i
                .notNull(group, "group"))
                .throwWhenInvalid();
        return OrderCollection.of(repository().getByGroup(group));
    }
}
