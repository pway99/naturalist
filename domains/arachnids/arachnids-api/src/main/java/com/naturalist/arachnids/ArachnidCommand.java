package com.naturalist.arachnids;

import com.naturalist.data.EntityCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.Set;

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

    PhotoCommand photos();

    DescriptionCommand descriptions();

    /**
     * Use-case command: orders, families and genera holding the placeholder are described from what the authority says
     * of them.
     */
    interface DescriptionCommand {

        /**
         * Writes each rank's description anew from EOL's facts for its page (the ranks placed together from one
         * lineage, their facts read once), saves it, and cites the facts it states. Only a rank still holding the
         * placeholder is described: a rank gone from the catalogue, or no longer the placeholder, is skipped and
         * counted at INFO ({@code rankCatalogued}, {@code isPlaceholder}), and one the writer falls back on keeps the
         * placeholder, cites nothing and is counted at WARN. None of those throws.
         *
         * @throws com.naturalist.exception.InvariantViolationException when {@code ranks} is null or holds anything
         *         but an order, family or genus name, or a description built at save fails its rules
         */
        void describe(Set<ArachnidRankName> ranks);
    }

    /**
     * Use-case command: a naturalist's journal photo, approved for a public arachnid page, kept as an observation and an image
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
        void share(ArachnidRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn);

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
        void withdraw(ArachnidRankName subject, PhotoId photo, NaturalistName naturalist);
    }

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
