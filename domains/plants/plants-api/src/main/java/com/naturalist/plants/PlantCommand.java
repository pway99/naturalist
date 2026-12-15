package com.naturalist.plants;

import com.naturalist.data.EntityCommand;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

/**
 * Namespace command for the plants bounded context: the single discoverable entry point for
 * mutating plant catalog data. Symmetric write-side analogue of {@link PlantQuery}.
 *
 * <p>Each nested command is entity-level: it extends {@link EntityCommand} and operates on a
 * single repository. Writes that span several entities belong to a use case, not here.
 *
 * <pre>{@code
 * plantCommand.species().insert(newSpecies);
 * plantCommand.observations().insert(observation);
 * }</pre>
 */
public interface PlantCommand {

    OrderCommand orders();

    FamilyCommand families();

    GenusCommand genera();

    SpeciesCommand species();

    ImageCommand images();

    ObservationCommand observations();

    /** Entity-level command surface for {@link PlantOrder}. */
    interface OrderCommand extends EntityCommand<PlantOrderName, PlantOrder> {
    }

    /** Entity-level command surface for {@link PlantFamily}. */
    interface FamilyCommand extends EntityCommand<PlantFamilyName, PlantFamily> {
    }

    /** Entity-level command surface for {@link PlantGenus}. */
    interface GenusCommand extends EntityCommand<PlantGenusName, PlantGenus> {
    }

    /** Entity-level command surface for {@link PlantSpecies}. */
    interface SpeciesCommand extends EntityCommand<PlantSpeciesName, PlantSpecies> {
    }

    /** Entity-level command surface for {@link OrganismImage}. */
    interface ImageCommand extends EntityCommand<PlantImageId,
            OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> {
    }

    /** Entity-level command surface for {@link OrganismObservation}. */
    interface ObservationCommand extends EntityCommand<PlantObservationId,
            OrganismObservation<PlantObservationId, PlantRankName>> {
    }
}
