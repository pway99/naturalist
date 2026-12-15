package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityCommand;
import com.naturalist.infrastructure.DomainService;

@DomainService
class ArachnidSpeciesCommandImpl
        extends AbstractEntityCommand<ArachnidSpeciesName, ArachnidSpecies, ArachnidRepository.SpeciesRepository>
        implements ArachnidCommand.SpeciesCommand {

    ArachnidSpeciesCommandImpl(ArachnidRepository.SpeciesRepository repository) {
        super(repository);
    }
}
