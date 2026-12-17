package com.naturalist.insects;

import com.naturalist.data.EntityCommand;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * Namespace command for the insects bounded context — the single discoverable entry
 * point for mutating insect catalog data. Symmetric write-side analogue of
 * {@link InsectQuery}.
 *
 * <p>Nested commands scope to a single entity each:
 * <ul>
 *   <li>{@link SpeciesCommand} — {@link InsectSpeciesInfo} mutations.</li>
 *   <li>{@link ImageCommand} — {@link OrganismImage} mutations.</li>
 * </ul>
 *
 * <p><b>Scope.</b> The nested interfaces are <i>entity-level</i> commands — each
 * extends {@link EntityCommand} and operates on a single repository. Aggregate-level
 * write orchestration (e.g. inserting a species together with its images in one
 * transaction) does not belong on the nested types; it belongs as a top-level method
 * on this namespace, in a separate aggregate-command port, or in controller
 * orchestration. The current pilot ships entity commands only.
 *
 * <p><b>Usage:</b>
 * <pre>{@code
 * insectCommand.species().insert(newSpecies);
 * insectCommand.images().update(modifiedImage);
 * }</pre>
 */
public interface InsectCommand {

    SpeciesCommand species();

    ImageCommand images();

    ObservationCommand observations();

    OrderCommand orders();

    FamilyCommand families();

    GenusCommand genera();

    FeatureCommand features();

    FeatureAssignmentCommand featureAssignments();

    SightingCommand sightings();

    PhotoCommand photos();

    DescriptionCommand descriptions();

    /**
     * Use-case command: an admin has an order, family or genus described again from what the authority says of it.
     */
    interface DescriptionCommand {

        /**
         * Writes {@code rank}'s description anew from EOL's facts for its page, saves it, cites the facts it states,
         * and answers it. Only a rank still holding the placeholder is redescribed; text a person wrote is never
         * overwritten. Each refusal is counted where it is thrown.
         *
         * @throws com.naturalist.exception.InvariantViolationException when {@code rank} is null or not an order,
         *         family or genus name, or the description built at save fails its rules
         * @throws RankNotCataloguedException when the catalogue holds no such rank (counted as {@code rankCatalogued});
         *         nothing is written and no model is called
         * @throws DescriptionNotAPlaceholderException when its description is not the placeholder (counted as
         *         {@code isPlaceholder}); nothing is written and no model is called
         * @throws DescriptionNotWrittenException when EOL does not know the rank or the writer fell back to the
         *         placeholder; nothing is written or cited
         */
        Description redescribe(InsectRankName rank);
    }

    /**
     * Use-case command: a naturalist's journal photo, approved for a public insect page, kept as an observation and
     * an image under it.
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
        void share(InsectRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn);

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
        void withdraw(InsectRankName subject, PhotoId photo, NaturalistName naturalist);
    }

    /**
     * Use-case command: the notes on a naturalist's own field sightings of an insect.
     */
    interface SightingCommand {

        /**
         * Replaces the field notes of the viewer's own observation. Blank notes clear the field.
         *
         * @throws NotesNotSavedException when the observation is missing or the viewer did not record it —
         *         nothing changes, and the one answer covers both, so the id alone reveals nothing
         */
        void updateNotes(InsectObservationId observationId, NaturalistName viewer, @Nullable String notes);
    }

    /**
     * Entity-level command surface for {@link InsectSpeciesInfo}.
     */
    interface SpeciesCommand extends EntityCommand<InsectSpeciesName, InsectSpeciesInfo> {
    }

    /**
     * Entity-level command surface for {@link OrganismImage}.
     */
    interface ImageCommand extends EntityCommand<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> {
    }

    /**
     * Entity-level command surface for {@link OrganismObservation}.
     */
    interface ObservationCommand
            extends EntityCommand<InsectObservationId, OrganismObservation<InsectObservationId, InsectRankName>> {
    }

    /**
     * Entity-level command surface for {@link InsectOrderInfo}.
     */
    interface OrderCommand extends EntityCommand<InsectOrderName, InsectOrderInfo> {
    }

    /**
     * Entity-level command surface for {@link InsectFamilyInfo}.
     */
    interface FamilyCommand extends EntityCommand<InsectFamilyName, InsectFamilyInfo> {
    }

    /**
     * Entity-level command surface for {@link InsectGenusInfo}.
     */
    interface GenusCommand extends EntityCommand<InsectGenusName, InsectGenusInfo> {
    }

    /**
     * Entity-level command surface for {@link InsectFeature}.
     */
    interface FeatureCommand extends EntityCommand<InsectFeatureId, InsectFeature> {
    }

    /**
     * Entity-level command surface for {@link OrganismFeatureAssignment}.
     */
    interface FeatureAssignmentCommand
            extends EntityCommand<InsectFeatureAssignmentId,
            OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> {
    }
}
