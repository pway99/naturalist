package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The six plant entity write ports as one injectable unit, so transactions and use cases can
 * take them without depending on {@link PlantCommand}.
 */
@DomainService
final class PlantEntityCommands {

    private final PlantCommand.OrderCommand orderCommand;
    private final PlantCommand.FamilyCommand familyCommand;
    private final PlantCommand.GenusCommand genusCommand;
    private final PlantCommand.SpeciesCommand speciesCommand;
    private final PlantCommand.ImageCommand imageCommand;
    private final PlantCommand.ObservationCommand observationCommand;

    PlantEntityCommands(PlantCommand.OrderCommand orderCommand,
                        PlantCommand.FamilyCommand familyCommand,
                        PlantCommand.GenusCommand genusCommand,
                        PlantCommand.SpeciesCommand speciesCommand,
                        PlantCommand.ImageCommand imageCommand,
                        PlantCommand.ObservationCommand observationCommand) {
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

    PlantCommand.OrderCommand orders() {
        return orderCommand;
    }

    PlantCommand.FamilyCommand families() {
        return familyCommand;
    }

    PlantCommand.GenusCommand genera() {
        return genusCommand;
    }

    PlantCommand.SpeciesCommand species() {
        return speciesCommand;
    }

    PlantCommand.ImageCommand images() {
        return imageCommand;
    }

    PlantCommand.ObservationCommand observations() {
        return observationCommand;
    }
}
