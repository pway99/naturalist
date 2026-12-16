package com.naturalist.arachnids;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.ObservedPhoto;

import java.util.Objects;

/**
 * Writes a shared photo atomically: the observation first, then the image that references it, so the image's
 * {@code observationId} resolves on insert. {@link Transaction#execute} observes the {@link ObservedPhoto}'s
 * invariants before anything is written.
 *
 * <p>Writes through the {@link ArachnidEntityCommands} bundle, not {@link ArachnidCommand}, so the photo command composed
 * into the namespace can depend on it without a constructor cycle.
 */
@DomainService
class ArachnidSharePhotoTransaction
        extends Transaction<ObservedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

    private final ArachnidEntityCommands commands;

    ArachnidSharePhotoTransaction(ArachnidEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    protected void doExecute(ObservedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> shared) {
        commands.observations().insert(shared.observation());
        commands.images().insert(shared.image());
    }
}
