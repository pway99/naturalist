package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import com.naturalist.plants.PlantSpeciesName;

import java.util.Set;

/**
 * Namespace query for the insect life stage sub-context — the single discoverable
 * entry point for reading {@link LifeStage} data.
 *
 * <p>Mirrors {@code InsectQuery}: the outer namespace is a public interface, the
 * nested entity query carries the {@link EntityQuery} contract.
 *
 * <p><b>Usage:</b>
 * <pre>{@code
 * insectLifeStageQuery.lifeStages().getByName(lifeStageName);
 * insectLifeStageQuery.lifeStages().forParentName(speciesName);
 * insectLifeStageQuery.lifeStages().forParentName(genusName);
 * insectLifeStageQuery.lifeStages().forParentName(familyName);
 * }</pre>
 */
public interface InsectLifeStageQuery {

    LifeStageEntityQuery lifeStages();

    interface LifeStageEntityQuery
            extends EntityQuery<LifeStageName, LifeStage, LifeStageCollection> {

        LifeStageCollection forParentName(InsectRankName parentName);

        /** The stages of every named parent (a species with its genus and family) in one read. */
        LifeStageCollection forParentNames(Set<InsectRankName> parentNames);

        /** The stages naming any of the plants in their hostPlants or nectarSources. */
        LifeStageCollection forPlants(Set<PlantSpeciesName> plants);

        /** The stages whose chemistryRole names any of the compounds. */
        LifeStageCollection forCompounds(Set<CompoundName> compounds);
    }
}
