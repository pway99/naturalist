package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class ArachnidGenusCommandImpl
        extends AbstractEntityCommand<ArachnidGenusName, ArachnidGenus, ArachnidRepository.GenusRepository>
        implements ArachnidCommand.GenusCommand {

    ArachnidGenusCommandImpl(ArachnidRepository.GenusRepository repository) {
        super(repository);
    }
}
