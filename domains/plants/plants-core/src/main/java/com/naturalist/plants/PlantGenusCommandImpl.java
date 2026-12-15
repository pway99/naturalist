package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class PlantGenusCommandImpl
        extends AbstractEntityCommand<PlantGenusName, PlantGenus, PlantRepository.GenusRepository>
        implements PlantCommand.GenusCommand {

    PlantGenusCommandImpl(PlantRepository.GenusRepository repository) {
        super(repository);
    }
}
