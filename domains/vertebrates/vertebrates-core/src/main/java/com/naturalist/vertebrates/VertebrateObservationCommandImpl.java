package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismObservation;

@DomainService
class VertebrateObservationCommandImpl
        extends AbstractEntityCommand<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>, VertebrateRepository.ObservationRepository>
        implements VertebrateCommand.ObservationCommand {

    VertebrateObservationCommandImpl(VertebrateRepository.ObservationRepository repository) {
        super(repository);
    }
}
