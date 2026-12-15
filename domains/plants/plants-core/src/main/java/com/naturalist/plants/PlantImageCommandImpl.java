package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;

@DomainService
class PlantImageCommandImpl
        extends AbstractEntityCommand<PlantImageId, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>, PlantRepository.ImageRepository>
        implements PlantCommand.ImageCommand {

    PlantImageCommandImpl(PlantRepository.ImageRepository repository) {
        super(repository);
    }
}
