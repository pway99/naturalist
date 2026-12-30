package com.naturalist.vertebrates;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.WithdrawnPhoto;

import java.util.stream.Collectors;

/**
 * Takes a shared photo off one rank atomically: the images that reference it first, then the observations they sat
 * under, so no image is left pointing at a removed observation. {@link Transaction#execute} observes the
 * {@link WithdrawnPhoto}'s invariants before anything is removed.
 *
 * <p>Removes through the repositories, which own the delete; the entity commands write only.
 */
@DomainService
class VertebrateWithdrawPhotoTransaction
        extends Transaction<WithdrawnPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    private final VertebrateRepository.ImageRepository images;
    private final VertebrateRepository.ObservationRepository observations;

    VertebrateWithdrawPhotoTransaction(VertebrateRepository.ImageRepository images,
                                       VertebrateRepository.ObservationRepository observations) {
        this.images = images;
        this.observations = observations;
    }

    @Override
    protected void doExecute(WithdrawnPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> withdrawn) {
        images.deleteAll(withdrawn.images().stream()
                .map(OrganismImage::id)
                .collect(Collectors.toSet()));
        observations.deleteAll(withdrawn.observations());
    }
}
