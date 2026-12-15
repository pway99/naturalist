package com.naturalist.arachnids;

import com.naturalist.data.EntityCommand;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

/**
 * Namespace command for the arachnids bounded context: the single discoverable entry point for
 * mutating arachnid catalog data. Symmetric write-side analogue of {@link ArachnidQuery}.
 *
 * <p>Each nested command is entity-level: it extends {@link EntityCommand} and operates on a
 * single repository. Writes that span several entities belong to a use case, not here.
 *
 * <pre>{@code
 * arachnidCommand.families().insert(newFamily);
 * arachnidCommand.observations().insert(observation);
 * }</pre>
 */
public interface ArachnidCommand {

    OrderCommand orders();

    FamilyCommand families();

    GenusCommand genera();

    SpeciesCommand species();

    ImageCommand images();

    ObservationCommand observations();

    /** Entity-level command surface for {@link ArachnidOrder}. */
    interface OrderCommand extends EntityCommand<ArachnidOrderName, ArachnidOrder> {
    }

    /** Entity-level command surface for {@link ArachnidFamily}. */
    interface FamilyCommand extends EntityCommand<ArachnidFamilyName, ArachnidFamily> {
    }

    /** Entity-level command surface for {@link ArachnidGenus}. */
    interface GenusCommand extends EntityCommand<ArachnidGenusName, ArachnidGenus> {
    }

    /** Entity-level command surface for {@link ArachnidSpecies}. */
    interface SpeciesCommand extends EntityCommand<ArachnidSpeciesName, ArachnidSpecies> {
    }

    /** Entity-level command surface for {@link OrganismImage}. */
    interface ImageCommand extends EntityCommand<ArachnidImageId,
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {
    }

    /** Entity-level command surface for {@link OrganismObservation}. */
    interface ObservationCommand extends EntityCommand<ArachnidObservationId,
            OrganismObservation<ArachnidObservationId, ArachnidRankName>> {
    }
}
