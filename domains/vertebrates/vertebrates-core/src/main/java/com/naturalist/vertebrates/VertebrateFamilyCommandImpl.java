package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class VertebrateFamilyCommandImpl
        extends AbstractEntityCommand<VertebrateFamilyName, VertebrateFamily, VertebrateRepository.FamilyRepository>
        implements VertebrateCommand.FamilyCommand {

    VertebrateFamilyCommandImpl(VertebrateRepository.FamilyRepository repository) {
        super(repository);
    }
}
