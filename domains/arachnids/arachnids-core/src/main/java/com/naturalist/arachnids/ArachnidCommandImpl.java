package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class ArachnidCommandImpl implements ArachnidCommand {

    private final ArachnidEntityCommands commands;

    private final PhotoCommand photos;

    private final DescriptionCommand descriptions;

    ArachnidCommandImpl(ArachnidEntityCommands commands, PhotoCommand photos, DescriptionCommand descriptions) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(photos, "photos");
        this.commands = commands;
        Objects.requireNonNull(descriptions, "descriptions");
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
