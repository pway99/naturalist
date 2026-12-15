package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class ArachnidFamilyCommandImpl
        extends AbstractEntityCommand<ArachnidFamilyName, ArachnidFamily, ArachnidRepository.FamilyRepository>
        implements ArachnidCommand.FamilyCommand {

    ArachnidFamilyCommandImpl(ArachnidRepository.FamilyRepository repository) {
        super(repository);
    }
}
