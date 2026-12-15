package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismObservation;

@DomainService
class PlantObservationCommandImpl
        extends AbstractEntityCommand<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>, PlantRepository.ObservationRepository>
        implements PlantCommand.ObservationCommand {

    PlantObservationCommandImpl(PlantRepository.ObservationRepository repository) {
        super(repository);
    }
}
