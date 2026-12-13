package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import com.naturalist.insects.lifestage.InsectLifeStageQuery.LifeStageEntityQuery;
import com.naturalist.plants.PlantSpeciesName;

import java.util.Set;

@DomainService
class InsectLifeStageEntityQueryImpl
        extends AbstractEntityQuery<
        LifeStageName,
        LifeStage,
        LifeStageCollection,
        LifeStageRepository.LifeStageEntityRepository>
        implements LifeStageEntityQuery {

    InsectLifeStageEntityQueryImpl(LifeStageRepository.LifeStageEntityRepository repository) {
        super(repository);
    }

    @Override
    public LifeStageCollection findByNameSet(Set<LifeStageName> names) {
        observer().arguments("findByNameSet", i -> i.entityNameCollection(names, "names"))
                .throwWhenInvalid();
        return LifeStageCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public LifeStageCollection forParentName(InsectRankName parentName) {
        observer().arguments("forParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return LifeStageCollection.of(repository().getByParentName(parentName));
    }

    @Override
    public LifeStageCollection forParentNames(Set<InsectRankName> parentNames) {
        observer().arguments("forParentNames", i -> i.identifierSet(parentNames, "parentNames"))
                .throwWhenInvalid();
        return LifeStageCollection.of(repository().getByParentNames(parentNames));
    }

    @Override
    public LifeStageCollection forPlants(Set<PlantSpeciesName> plants) {
        observer().arguments("forPlants", i -> i.identifierSet(plants, "plants"))
                .throwWhenInvalid();
        return LifeStageCollection.of(repository().getByPlants(plants));
    }

    @Override
    public LifeStageCollection forCompounds(Set<CompoundName> compounds) {
        observer().arguments("forCompounds", i -> i.identifierSet(compounds, "compounds"))
                .throwWhenInvalid();
        return LifeStageCollection.of(repository().getByCompounds(compounds));
    }
}
