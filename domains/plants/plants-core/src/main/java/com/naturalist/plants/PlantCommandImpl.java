package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class PlantCommandImpl implements PlantCommand {

    private final PlantEntityCommands commands;

    private final PhotoCommand photos;

    PlantCommandImpl(PlantEntityCommands commands, PhotoCommand photos) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(photos, "photos");
        this.commands = commands;
        this.photos = photos;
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

    @Override
    public PhotoCommand photos() {
        return photos;
    }
}
