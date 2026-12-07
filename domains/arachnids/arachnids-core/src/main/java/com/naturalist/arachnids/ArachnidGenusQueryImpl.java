package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.GenusCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class ArachnidGenusQueryImpl
        extends AbstractEntityQuery<
        ArachnidGenusName,
        ArachnidGenus,
        GenusCollection,
        ArachnidRepository.GenusRepository>
        implements ArachnidQuery.GenusQuery {

    ArachnidGenusQueryImpl(ArachnidRepository.GenusRepository repository) {
        super(repository);
    }

    @Override
    public GenusCollection findByNameSet(Set<ArachnidGenusName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public GenusCollection forFamilyName(ArachnidFamilyName familyName) {
        observer().arguments("forFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByFamilyName(familyName));
    }

    @Override
    public GenusCollection forFamilyNames(Set<ArachnidFamilyName> familyNames) {
        observer().arguments("forFamilyNames", i -> i.entityNameCollection(familyNames, "familyNames"))
                .throwWhenInvalid();
        return GenusCollection.of(repository().getByFamilyNames(familyNames));
    }
}
