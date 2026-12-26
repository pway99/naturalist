package com.naturalist.insects;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.RemovedPhoto;

import java.util.stream.Collectors;

/**
 * Takes a photo off one rank atomically: the images that reference it first, then the observations nothing else sits
 * under, so no image is left pointing at a removed observation. {@link Transaction#execute} observes the
 * {@link RemovedPhoto}'s invariants before anything is removed.
 *
 * <p>Removes through the repositories, which own the delete; the entity commands write only.
 */
@DomainService
class InsectRemoveRankPhotoTransaction
        extends Transaction<RemovedPhoto<InsectImageId, InsectObservationId, InsectRankName>> {

    private final InsectRepository.ImageRepository images;
    private final InsectRepository.ObservationRepository observations;

    InsectRemoveRankPhotoTransaction(InsectRepository.ImageRepository images,
                                     InsectRepository.ObservationRepository observations) {
        this.images = images;
        this.observations = observations;
    }

    @Override
    protected void doExecute(RemovedPhoto<InsectImageId, InsectObservationId, InsectRankName> removed) {
        observer().arguments("doExecute", i -> i
                .aggregate(removed, "removed"))
                .throwWhenInvalid();
        images.deleteAll(removed.images().stream()
                .map(OrganismImage::id)
                .collect(Collectors.toSet()));
        observations.deleteAll(removed.observations());
    }
}
