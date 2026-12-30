package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;

@DomainService
class VertebrateImageCommandImpl
        extends AbstractEntityCommand<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>, VertebrateRepository.ImageRepository>
        implements VertebrateCommand.ImageCommand {

    VertebrateImageCommandImpl(VertebrateRepository.ImageRepository repository) {
        super(repository);
    }
}
