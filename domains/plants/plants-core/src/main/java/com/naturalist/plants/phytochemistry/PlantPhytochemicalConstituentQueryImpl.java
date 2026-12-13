package com.naturalist.plants.phytochemistry;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.plants.PlantRankName;

import java.util.Set;

@DomainService
class PlantPhytochemicalConstituentQueryImpl
        extends AbstractEntityQuery<PhytochemicalConstituentName, PhytochemicalConstituent, PhytochemicalConstituentCollection, PhytochemicalConstituentRepository>
        implements PhytochemicalConstituentQuery {

    PlantPhytochemicalConstituentQueryImpl(PhytochemicalConstituentRepository repository) {
        super(repository);
    }

    @Override
    public PhytochemicalConstituentCollection findByNameSet(Set<PhytochemicalConstituentName> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return PhytochemicalConstituentCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public PhytochemicalConstituentCollection forPlantName(PlantRankName plantName) {
        observer().arguments("forPlantName", i -> i
                .identifier(plantName, "plantName"))
                .throwWhenInvalid();
        return PhytochemicalConstituentCollection.of(repository().getByPlantName(plantName));
    }

    @Override
    public PhytochemicalConstituentCollection forCompoundName(CompoundName compoundName) {
        observer().arguments("forCompoundName", i -> i
                .entityName(compoundName, "compoundName"))
                .throwWhenInvalid();
        return PhytochemicalConstituentCollection.of(repository().getByCompoundName(compoundName));
    }

    @Override
    public PhytochemicalConstituentCollection forPlantNames(Set<PlantRankName> plantNames) {
        observer().arguments("forPlantNames", i -> i.identifierSet(plantNames, "plantNames"))
                .throwWhenInvalid();
        return PhytochemicalConstituentCollection.of(repository().getByPlantNames(plantNames));
    }

    @Override
    public PhytochemicalConstituentCollection forCompoundNames(Set<CompoundName> compoundNames) {
        observer().arguments("forCompoundNames", i -> i.identifierSet(compoundNames, "compoundNames"))
                .throwWhenInvalid();
        return PhytochemicalConstituentCollection.of(repository().getByCompoundNames(compoundNames));
    }
}
