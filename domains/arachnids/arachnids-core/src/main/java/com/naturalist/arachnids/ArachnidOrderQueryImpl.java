package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.OrderCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class ArachnidOrderQueryImpl
        extends AbstractEntityQuery<
        ArachnidOrderName,
        ArachnidOrder,
        OrderCollection,
        ArachnidRepository.OrderRepository>
        implements ArachnidQuery.OrderQuery {

    ArachnidOrderQueryImpl(ArachnidRepository.OrderRepository repository) {
        super(repository);
    }

    @Override
    public OrderCollection findByNameSet(Set<ArachnidOrderName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return OrderCollection.of(repository().getByEntityNameSet(names));
    }
}
