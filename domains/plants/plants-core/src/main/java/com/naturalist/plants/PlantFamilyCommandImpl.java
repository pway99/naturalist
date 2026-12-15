package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class PlantFamilyCommandImpl
        extends AbstractEntityCommand<PlantFamilyName, PlantFamily, PlantRepository.FamilyRepository>
        implements PlantCommand.FamilyCommand {

    PlantFamilyCommandImpl(PlantRepository.FamilyRepository repository) {
        super(repository);
    }
}
