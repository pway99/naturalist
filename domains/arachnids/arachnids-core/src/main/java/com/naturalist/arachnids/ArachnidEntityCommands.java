package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The six arachnid entity write ports as one injectable unit, so transactions and use cases can
 * take them without depending on {@link ArachnidCommand}.
 */
@DomainService
final class ArachnidEntityCommands {

    private final ArachnidCommand.OrderCommand orderCommand;
    private final ArachnidCommand.FamilyCommand familyCommand;
    private final ArachnidCommand.GenusCommand genusCommand;
    private final ArachnidCommand.SpeciesCommand speciesCommand;
    private final ArachnidCommand.ImageCommand imageCommand;
    private final ArachnidCommand.ObservationCommand observationCommand;

    ArachnidEntityCommands(ArachnidCommand.OrderCommand orderCommand,
                           ArachnidCommand.FamilyCommand familyCommand,
                           ArachnidCommand.GenusCommand genusCommand,
                           ArachnidCommand.SpeciesCommand speciesCommand,
                           ArachnidCommand.ImageCommand imageCommand,
                           ArachnidCommand.ObservationCommand observationCommand) {
        Objects.requireNonNull(orderCommand, "orderCommand");
        Objects.requireNonNull(familyCommand, "familyCommand");
        Objects.requireNonNull(genusCommand, "genusCommand");
        Objects.requireNonNull(speciesCommand, "speciesCommand");
        Objects.requireNonNull(imageCommand, "imageCommand");
        Objects.requireNonNull(observationCommand, "observationCommand");
        this.orderCommand = orderCommand;
        this.familyCommand = familyCommand;
        this.genusCommand = genusCommand;
        this.speciesCommand = speciesCommand;
        this.imageCommand = imageCommand;
        this.observationCommand = observationCommand;
    }

    ArachnidCommand.OrderCommand orders() {
        return orderCommand;
    }

    ArachnidCommand.FamilyCommand families() {
        return familyCommand;
    }

    ArachnidCommand.GenusCommand genera() {
        return genusCommand;
    }

    ArachnidCommand.SpeciesCommand species() {
        return speciesCommand;
    }

    ArachnidCommand.ImageCommand images() {
        return imageCommand;
    }

    ArachnidCommand.ObservationCommand observations() {
        return observationCommand;
    }
}
