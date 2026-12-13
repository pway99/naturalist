package com.naturalist.plants.phytochemistry;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityQuery;
import com.naturalist.plants.PlantRankName;

import java.util.Set;

/**
 * Read surface for the phytochemistry sub-context. N=1 collapse (ADR-020): the sub-context
 * holds a single entity, so this query <em>is</em> the entity query — no wrapping
 * namespace, no accessor. Mirrors the top-level convention insects uses.
 */
public interface PhytochemicalConstituentQuery extends EntityQuery<PhytochemicalConstituentName, PhytochemicalConstituent, PhytochemicalConstituentCollection> {

    PhytochemicalConstituentCollection forPlantName(PlantRankName plantRankName);

    PhytochemicalConstituentCollection forCompoundName(CompoundName compoundName);

    /** The constituents of every named plant (species, genus and family may be mixed) in one read. */
    PhytochemicalConstituentCollection forPlantNames(Set<PlantRankName> plantNames);

    /** The constituents of every named compound in one read. */
    PhytochemicalConstituentCollection forCompoundNames(Set<CompoundName> compoundNames);
}
