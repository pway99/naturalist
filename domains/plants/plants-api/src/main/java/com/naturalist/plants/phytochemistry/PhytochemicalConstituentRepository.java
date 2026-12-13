package com.naturalist.plants.phytochemistry;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityRepository;
import com.naturalist.plants.PlantRankName;

import java.util.List;
import java.util.Set;

/**
 * Persistence port for the phytochemistry sub-context. N=1 collapse (ADR-020): a top-level
 * package-private interface rather than a namespace class, since the sub-context
 * holds a single entity.
 */
interface PhytochemicalConstituentRepository extends EntityRepository<PhytochemicalConstituentName, PhytochemicalConstituent> {

    List<PhytochemicalConstituent> getByPlantName(PlantRankName plantRankName);

    List<PhytochemicalConstituent> getByCompoundName(CompoundName compoundName);

    List<PhytochemicalConstituent> getByPlantNames(Set<PlantRankName> plantNames);

    List<PhytochemicalConstituent> getByCompoundNames(Set<CompoundName> compoundNames);
}
