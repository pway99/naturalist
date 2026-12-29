package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.SpeciesCollection;

import java.util.Set;

@DomainService
class VertebrateSpeciesQueryImpl
        extends AbstractEntityQuery<VertebrateSpeciesName, VertebrateSpecies, SpeciesCollection, VertebrateRepository.SpeciesRepository>
        implements VertebrateQuery.SpeciesQuery {

    VertebrateSpeciesQueryImpl(VertebrateRepository.SpeciesRepository repository) {
        super(repository);
    }

    @Override
    public SpeciesCollection findByNameSet(Set<VertebrateSpeciesName> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SpeciesCollection forGenusName(VertebrateGenusName genusName) {
        observer().arguments("forGenusName", i -> i
                .entityName(genusName, "genusName"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByGenusName(genusName));
    }

    @Override
    public SpeciesCollection forGenusNames(Set<VertebrateGenusName> genusNames) {
        observer().arguments("forGenusNames", i -> i
                .entityNameCollection(genusNames, "genusNames"))
                .throwWhenInvalid();
        return SpeciesCollection.of(repository().getByGenusNames(genusNames));
    }
}
