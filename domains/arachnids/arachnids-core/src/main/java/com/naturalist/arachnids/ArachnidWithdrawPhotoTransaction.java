package com.naturalist.arachnids;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.WithdrawnPhoto;

import java.util.Objects;

/**
 * Takes a shared photo off one rank atomically: the images that reference it first, then the observations they sat
 * under, so no image is left pointing at a removed observation. {@link Transaction#execute} observes the
 * {@link WithdrawnPhoto}'s invariants before anything is removed.
 *
 * <p>Removes through the repositories, which own the delete; the entity commands write only.
 */
@DomainService
class ArachnidWithdrawPhotoTransaction
        extends Transaction<WithdrawnPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

    private final ArachnidRepository.ImageRepository images;
    private final ArachnidRepository.ObservationRepository observations;

    ArachnidWithdrawPhotoTransaction(ArachnidRepository.ImageRepository images,
                                   ArachnidRepository.ObservationRepository observations) {
        this.images = Objects.requireNonNull(images, "images");
        this.observations = Objects.requireNonNull(observations, "observations");
    }

    @Override
    protected void doExecute(WithdrawnPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> withdrawn) {
        for (OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image : withdrawn.images()) {
            images.delete(image.id());
        }
        for (ArachnidObservationId observation : withdrawn.observations()) {
            observations.delete(observation);
        }
    }
}
