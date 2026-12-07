package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.SpeciesCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class ArachnidSpeciesQueryImpl
        extends AbstractEntityQuery<
        ArachnidSpeciesName,
        ArachnidSpecies,
        SpeciesCollection,
        ArachnidRepository.SpeciesRepository>
        implements ArachnidQuery.SpeciesQuery {

    ArachnidSpeciesQueryImpl(ArachnidRepository.SpeciesRepository repository) {
        super(repository);
    }

    @Override
    public SpeciesCollection findByNameSet(Set<ArachnidSpeciesName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SpeciesCollection forGenusName(ArachnidGenusName genusName) {
        observer().arguments("forGenusName", i -> i.entityName(genusName, "genusName"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByGenusName(genusName));
    }

    @Override
    public SpeciesCollection forGenusNames(Set<ArachnidGenusName> genusNames) {
        observer().arguments("forGenusNames", i -> i.entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByGenusNames(genusNames));
    }
}
