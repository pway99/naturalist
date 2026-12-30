package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class VertebrateSpeciesCommandImpl
        extends AbstractEntityCommand<VertebrateSpeciesName, VertebrateSpecies, VertebrateRepository.SpeciesRepository>
        implements VertebrateCommand.SpeciesCommand {

    VertebrateSpeciesCommandImpl(VertebrateRepository.SpeciesRepository repository) {
        super(repository);
    }
}
