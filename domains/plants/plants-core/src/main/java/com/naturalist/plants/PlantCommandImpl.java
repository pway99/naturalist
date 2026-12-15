package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class PlantCommandImpl implements PlantCommand {

    private final PlantEntityCommands commands;

    PlantCommandImpl(PlantEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    public OrderCommand orders() {
        return commands.orders();
    }

    @Override
    public FamilyCommand families() {
        return commands.families();
    }

    @Override
    public GenusCommand genera() {
        return commands.genera();
    }

    @Override
    public SpeciesCommand species() {
        return commands.species();
    }

    @Override
    public ImageCommand images() {
        return commands.images();
    }

    @Override
    public ObservationCommand observations() {
        return commands.observations();
    }
}
