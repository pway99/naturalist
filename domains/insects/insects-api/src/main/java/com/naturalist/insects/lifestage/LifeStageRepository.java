package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityRepository;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.LifeStageName;
import com.naturalist.plants.PlantSpeciesName;

import java.util.List;
import java.util.Set;

interface LifeStageRepository {
    interface LifeStageEntityRepository extends EntityRepository<LifeStageName, LifeStage> {

        List<LifeStage> getByParentName(InsectRankName parentName);

        List<LifeStage> getByParentNames(Set<InsectRankName> parentNames);

        List<LifeStage> getByPlants(Set<PlantSpeciesName> plants);

        List<LifeStage> getByCompounds(Set<CompoundName> compounds);
    }
}
