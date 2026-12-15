package com.naturalist.insects;

import com.naturalist.data.EntityCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import org.jspecify.annotations.Nullable;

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
