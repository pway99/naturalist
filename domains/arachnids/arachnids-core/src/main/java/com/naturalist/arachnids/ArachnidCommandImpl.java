package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class ArachnidCommandImpl implements ArachnidCommand {

    private final ArachnidEntityCommands commands;

    private final PhotoCommand photos;

    ArachnidCommandImpl(ArachnidEntityCommands commands, PhotoCommand photos) {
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
