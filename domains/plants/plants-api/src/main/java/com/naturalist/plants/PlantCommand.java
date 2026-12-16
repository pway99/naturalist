package com.naturalist.plants;

import com.naturalist.data.EntityCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;

import java.time.Instant;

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

    PhotoCommand photos();

    /**
     * Use-case command: a naturalist's journal photo, approved for a public plant page, kept as an observation and an image
     * under it.
     */
    interface PhotoCommand {

        /**
         * Records {@code photo} as {@code naturalist}'s observation of {@code subject} on {@code observedOn}, with the
         * image under it: one transaction, the observation first. The image references the same {@link PhotoId}; no
         * photo is copied. The observation carries no notes, location, area or identification.
         *
         * @throws com.naturalist.exception.InvariantViolationException when an argument is missing, or the
         *         catalogue holds no {@code subject} at its rank (counted as {@code subjectCatalogued}); nothing
         *         is written
         */
        void share(PlantRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn);

        /**
         * Takes {@code naturalist}'s {@code photo} off {@code subject}'s page: removes the images of that rank that
         * reference it and sit under one of the naturalist's observations, then those observations no other image of the
         * rank references, one transaction, the images first. A catalogue image of the same photo (no observation) and
         * another naturalist's are never touched. The photo itself stays stored. Idempotent: a rank with no such image
         * is left as it is, counted at INFO ({@code photoShared}), so a retried correction finishes without an error.
         *
         * @throws com.naturalist.exception.InvariantViolationException when an argument is missing; nothing is
         *         removed
         */
        void withdraw(PlantRankName subject, PhotoId photo, NaturalistName naturalist);
    }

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
