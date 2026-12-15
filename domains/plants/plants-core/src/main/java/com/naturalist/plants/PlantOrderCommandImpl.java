package com.naturalist.plants;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class PlantOrderCommandImpl
        extends AbstractEntityCommand<PlantOrderName, PlantOrder, PlantRepository.OrderRepository>
        implements PlantCommand.OrderCommand {

    PlantOrderCommandImpl(PlantRepository.OrderRepository repository) {
        super(repository);
    }
}
