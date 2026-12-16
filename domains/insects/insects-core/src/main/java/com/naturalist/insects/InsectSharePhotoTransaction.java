package com.naturalist.insects;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.ObservedPhoto;

import java.util.Objects;

/**
 * Writes a shared photo atomically: the observation first, then the image that references it, so the image's
 * {@code observationId} resolves on insert. {@link Transaction#execute} observes the {@link ObservedPhoto}'s
 * invariants before anything is written.
 *
 * <p>Writes through the {@link InsectEntityCommands} bundle, not {@link InsectCommand}, so the photo command composed
 * into the namespace can depend on it without a constructor cycle.
 */
@DomainService
class InsectSharePhotoTransaction
        extends Transaction<ObservedPhoto<InsectImageId, InsectObservationId, InsectRankName>> {

    private final InsectEntityCommands commands;

    InsectSharePhotoTransaction(InsectEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    protected void doExecute(ObservedPhoto<InsectImageId, InsectObservationId, InsectRankName> shared) {
        commands.observations().insert(shared.observation());
        commands.images().insert(shared.image());
    }
}
