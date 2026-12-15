package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class PlantSpeciesCommandImpl
        extends AbstractEntityCommand<PlantSpeciesName, PlantSpecies, PlantRepository.SpeciesRepository>
        implements PlantCommand.SpeciesCommand {

    PlantSpeciesCommandImpl(PlantRepository.SpeciesRepository repository) {
        super(repository);
    }
}
