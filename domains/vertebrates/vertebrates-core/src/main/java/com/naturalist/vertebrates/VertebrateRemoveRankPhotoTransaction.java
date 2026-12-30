package com.naturalist.vertebrates;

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
class VertebrateRemoveRankPhotoTransaction
        extends Transaction<RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    private final VertebrateRepository.ImageRepository images;
    private final VertebrateRepository.ObservationRepository observations;

    VertebrateRemoveRankPhotoTransaction(VertebrateRepository.ImageRepository images,
                                         VertebrateRepository.ObservationRepository observations) {
        this.images = images;
        this.observations = observations;
    }

    @Override
    protected void doExecute(RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> removed) {
        observer().arguments("doExecute", i -> i
                .aggregate(removed, "removed"))
                .throwWhenInvalid();
        images.deleteAll(removed.images().stream()
                .map(OrganismImage::id)
                .collect(Collectors.toSet()));
        observations.deleteAll(removed.observations());
    }
}
