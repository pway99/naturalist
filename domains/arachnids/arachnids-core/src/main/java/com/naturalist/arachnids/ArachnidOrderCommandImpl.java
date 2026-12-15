package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class ArachnidOrderCommandImpl
        extends AbstractEntityCommand<ArachnidOrderName, ArachnidOrder, ArachnidRepository.OrderRepository>
        implements ArachnidCommand.OrderCommand {

    ArachnidOrderCommandImpl(ArachnidRepository.OrderRepository repository) {
        super(repository);
    }
}
