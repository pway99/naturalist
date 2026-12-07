package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.FamilyCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class ArachnidFamilyQueryImpl
        extends AbstractEntityQuery<
        ArachnidFamilyName,
        ArachnidFamily,
        FamilyCollection,
        ArachnidRepository.FamilyRepository>
        implements ArachnidQuery.FamilyQuery {

    ArachnidFamilyQueryImpl(ArachnidRepository.FamilyRepository repository) {
        super(repository);
    }

    @Override
    public FamilyCollection findByNameSet(Set<ArachnidFamilyName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public FamilyCollection forOrderName(ArachnidOrderName orderName) {
        observer().arguments("forOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByOrderName(orderName));
    }

    @Override
    public FamilyCollection forOrderNames(Set<ArachnidOrderName> orderNames) {
        observer().arguments("forOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByOrderNames(orderNames));
    }
}
