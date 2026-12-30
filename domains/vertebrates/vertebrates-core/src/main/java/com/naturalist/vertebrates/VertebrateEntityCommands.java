package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;


/**
 * The six vertebrate entity write ports as one injectable unit, so transactions and use cases can
 * take them without depending on {@link VertebrateCommand}.
 */
@DomainService
final class VertebrateEntityCommands {

    private final VertebrateCommand.OrderCommand orderCommand;
    private final VertebrateCommand.FamilyCommand familyCommand;
    private final VertebrateCommand.GenusCommand genusCommand;
    private final VertebrateCommand.SpeciesCommand speciesCommand;
    private final VertebrateCommand.ImageCommand imageCommand;
    private final VertebrateCommand.ObservationCommand observationCommand;

    VertebrateEntityCommands(VertebrateCommand.OrderCommand orderCommand,
                             VertebrateCommand.FamilyCommand familyCommand,
                             VertebrateCommand.GenusCommand genusCommand,
                             VertebrateCommand.SpeciesCommand speciesCommand,
                             VertebrateCommand.ImageCommand imageCommand,
                             VertebrateCommand.ObservationCommand observationCommand) {
        this.orderCommand = orderCommand;
        this.familyCommand = familyCommand;
        this.genusCommand = genusCommand;
        this.speciesCommand = speciesCommand;
        this.imageCommand = imageCommand;
        this.observationCommand = observationCommand;
    }

    VertebrateCommand.OrderCommand orders() {
        return orderCommand;
    }

    VertebrateCommand.FamilyCommand families() {
        return familyCommand;
    }

    VertebrateCommand.GenusCommand genera() {
        return genusCommand;
    }

    VertebrateCommand.SpeciesCommand species() {
        return speciesCommand;
    }

    VertebrateCommand.ImageCommand images() {
        return imageCommand;
    }

    VertebrateCommand.ObservationCommand observations() {
        return observationCommand;
    }
}
