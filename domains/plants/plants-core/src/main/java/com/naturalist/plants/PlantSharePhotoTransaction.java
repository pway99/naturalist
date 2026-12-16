package com.naturalist.plants;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.ObservedPhoto;

import java.util.Objects;

/**
 * Writes a shared photo atomically: the observation first, then the image that references it, so the image's
 * {@code observationId} resolves on insert. {@link Transaction#execute} observes the {@link ObservedPhoto}'s
 * invariants before anything is written.
 *
 * <p>Writes through the {@link PlantEntityCommands} bundle, not {@link PlantCommand}, so the photo command composed
 * into the namespace can depend on it without a constructor cycle.
 */
@DomainService
class PlantSharePhotoTransaction
        extends Transaction<ObservedPhoto<PlantImageId, PlantObservationId, PlantRankName>> {

    private final PlantEntityCommands commands;

    PlantSharePhotoTransaction(PlantEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    protected void doExecute(ObservedPhoto<PlantImageId, PlantObservationId, PlantRankName> shared) {
        commands.observations().insert(shared.observation());
        commands.images().insert(shared.image());
    }
}
