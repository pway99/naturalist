package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class VertebrateOrderCommandImpl
        extends AbstractEntityCommand<VertebrateOrderName, VertebrateOrder, VertebrateRepository.OrderRepository>
        implements VertebrateCommand.OrderCommand {

    VertebrateOrderCommandImpl(VertebrateRepository.OrderRepository repository) {
        super(repository);
    }
}
