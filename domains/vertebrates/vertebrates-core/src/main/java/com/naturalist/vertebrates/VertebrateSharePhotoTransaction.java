package com.naturalist.vertebrates;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.ObservedPhoto;


/**
 * Writes a shared photo atomically: the observation first, then the image that references it, so the image's
 * {@code observationId} resolves on insert. {@link Transaction#execute} observes the {@link ObservedPhoto}'s
 * invariants before anything is written.
 *
 * <p>Writes through the entity commands, not {@link VertebrateCommand}, which is composed of the photo command that uses
 * this and would close a constructor cycle.
 */
@DomainService
class VertebrateSharePhotoTransaction
        extends Transaction<ObservedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    private final VertebrateCommand.ObservationCommand observations;
    private final VertebrateCommand.ImageCommand images;

    VertebrateSharePhotoTransaction(VertebrateCommand.ObservationCommand observations,
                                    VertebrateCommand.ImageCommand images) {
        this.observations = observations;
        this.images = images;
    }

    @Override
    protected void doExecute(ObservedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> shared) {
        observations.insert(shared.observation());
        images.insert(shared.image());
    }
}
