package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.FamilyCollection;

import java.util.Set;

@DomainService
class VertebrateFamilyQueryImpl
        extends AbstractEntityQuery<VertebrateFamilyName, VertebrateFamily, FamilyCollection, VertebrateRepository.FamilyRepository>
        implements VertebrateQuery.FamilyQuery {

    VertebrateFamilyQueryImpl(VertebrateRepository.FamilyRepository repository) {
        super(repository);
    }

    @Override
    public FamilyCollection findByNameSet(Set<VertebrateFamilyName> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public FamilyCollection forOrderName(VertebrateOrderName orderName) {
        observer().arguments("forOrderName", i -> i
                .entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByOrderName(orderName));
    }

    @Override
    public FamilyCollection forOrderNames(Set<VertebrateOrderName> orderNames) {
        observer().arguments("forOrderNames", i -> i
                .entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return FamilyCollection.of(repository().getByOrderNames(orderNames));
    }
}
