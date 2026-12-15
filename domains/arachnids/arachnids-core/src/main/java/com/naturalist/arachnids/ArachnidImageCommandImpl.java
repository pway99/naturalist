package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;

@DomainService
class ArachnidImageCommandImpl
        extends AbstractEntityCommand<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>, ArachnidRepository.ImageRepository>
        implements ArachnidCommand.ImageCommand {

    ArachnidImageCommandImpl(ArachnidRepository.ImageRepository repository) {
        super(repository);
    }
}
