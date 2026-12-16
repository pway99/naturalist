package com.naturalist.insects;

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
class InsectWithdrawPhotoTransaction
        extends Transaction<WithdrawnPhoto<InsectImageId, InsectObservationId, InsectRankName>> {

    private final InsectRepository.ImageRepository images;
    private final InsectRepository.ObservationRepository observations;

    InsectWithdrawPhotoTransaction(InsectRepository.ImageRepository images,
                                   InsectRepository.ObservationRepository observations) {
        this.images = Objects.requireNonNull(images, "images");
        this.observations = Objects.requireNonNull(observations, "observations");
    }

    @Override
    protected void doExecute(WithdrawnPhoto<InsectImageId, InsectObservationId, InsectRankName> withdrawn) {
        for (OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image : withdrawn.images()) {
            images.delete(image.id());
        }
        for (InsectObservationId observation : withdrawn.observations()) {
            observations.delete(observation);
        }
    }
}
