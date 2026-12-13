package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.LifeStageName;
import com.naturalist.plants.PlantSpeciesName;

import java.util.List;
import java.util.Set;

@MockDomainService
public class InsectLifeStageEntityRepositoryMock
        extends AbstractTestEntityRepository<LifeStageName, LifeStage, InsectLifeStageTestEntitySource>
        implements LifeStageRepository.LifeStageEntityRepository {

    protected InsectLifeStageEntityRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<LifeStage> getByParentName(InsectRankName parentName) {
        observer().arguments("getByParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(stage -> parentName.equals(stage.parentName()))
                .toList();
    }

    @Override
    public List<LifeStage> getByParentNames(Set<InsectRankName> parentNames) {
        observer().arguments("getByParentNames", i -> i.identifierSet(parentNames, "parentNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(stage -> parentNames.contains(stage.parentName()))
                .toList();
    }

    @Override
    public List<LifeStage> getByPlants(Set<PlantSpeciesName> plants) {
        observer().arguments("getByPlants", i -> i.identifierSet(plants, "plants"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(stage -> switch (stage) {
                    // match guards: a stored stage with a missing list matches nothing and is handed on elsewhere
                    case LarvaStage larva -> larva.hostPlants() != null
                            && larva.hostPlants().stream().anyMatch(plants::contains);
                    case AdultStage adult -> adult.nectarSources() != null
                            && adult.nectarSources().stream().anyMatch(plants::contains);
                    case EggStage egg -> false;
                    case PupaStage pupa -> false;
                })
                .toList();
    }

    @Override
    public List<LifeStage> getByCompounds(Set<CompoundName> compounds) {
        observer().arguments("getByCompounds", i -> i.identifierSet(compounds, "compounds"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(stage -> stage.chemistryRole() != null
                        && stage.chemistryRole().compounds().stream().anyMatch(compounds::contains))
                .toList();
    }

}
