package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class VertebrateGenusCommandImpl
        extends AbstractEntityCommand<VertebrateGenusName, VertebrateGenus, VertebrateRepository.GenusRepository>
        implements VertebrateCommand.GenusCommand {

    VertebrateGenusCommandImpl(VertebrateRepository.GenusRepository repository) {
        super(repository);
    }
}
