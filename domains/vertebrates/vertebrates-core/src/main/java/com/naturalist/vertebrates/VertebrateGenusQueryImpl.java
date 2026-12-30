package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.GenusCollection;

import java.util.Set;

@DomainService
class VertebrateGenusQueryImpl
        extends AbstractEntityQuery<VertebrateGenusName, VertebrateGenus, GenusCollection, VertebrateRepository.GenusRepository>
        implements VertebrateQuery.GenusQuery {

    VertebrateGenusQueryImpl(VertebrateRepository.GenusRepository repository) {
        super(repository);
    }

    @Override
    public GenusCollection findByNameSet(Set<VertebrateGenusName> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public GenusCollection forFamilyName(VertebrateFamilyName familyName) {
        observer().arguments("forFamilyName", i -> i
                .entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByFamilyName(familyName));
    }

    @Override
    public GenusCollection forFamilyNames(Set<VertebrateFamilyName> familyNames) {
        observer().arguments("forFamilyNames", i -> i
                .entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByFamilyNames(familyNames));
    }
}
