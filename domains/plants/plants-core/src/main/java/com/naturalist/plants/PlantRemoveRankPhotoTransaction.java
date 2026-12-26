package com.naturalist.plants;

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
class PlantRemoveRankPhotoTransaction
        extends Transaction<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>> {

    private final PlantRepository.ImageRepository images;
    private final PlantRepository.ObservationRepository observations;

    PlantRemoveRankPhotoTransaction(PlantRepository.ImageRepository images,
                                    PlantRepository.ObservationRepository observations) {
        this.images = images;
        this.observations = observations;
    }

    @Override
    protected void doExecute(RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName> removed) {
        observer().arguments("doExecute", i -> i
                .aggregate(removed, "removed"))
                .throwWhenInvalid();
        images.deleteAll(removed.images().stream()
                .map(OrganismImage::id)
                .collect(Collectors.toSet()));
        observations.deleteAll(removed.observations());
    }
}
