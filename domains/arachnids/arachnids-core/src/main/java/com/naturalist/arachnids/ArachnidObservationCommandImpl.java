package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismObservation;

@DomainService
class ArachnidObservationCommandImpl
        extends AbstractEntityCommand<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>, ArachnidRepository.ObservationRepository>
        implements ArachnidCommand.ObservationCommand {

    ArachnidObservationCommandImpl(ArachnidRepository.ObservationRepository repository) {
        super(repository);
    }
}
