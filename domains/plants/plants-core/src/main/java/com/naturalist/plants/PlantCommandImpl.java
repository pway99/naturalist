package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class PlantCommandImpl implements PlantCommand {

    private final PlantEntityCommands commands;

    private final PhotoCommand photos;

    private final DescriptionCommand descriptions;

    PlantCommandImpl(PlantEntityCommands commands, PhotoCommand photos, DescriptionCommand descriptions) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(photos, "photos");
        Objects.requireNonNull(descriptions, "descriptions");
        this.commands = commands;
        this.photos = photos;
        this.descriptions = descriptions;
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

    @Override
    public DescriptionCommand descriptions() {
        return descriptions;
    }
}
