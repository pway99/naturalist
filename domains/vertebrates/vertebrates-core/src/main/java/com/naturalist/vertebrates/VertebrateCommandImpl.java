package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;


@DomainService
class VertebrateCommandImpl implements VertebrateCommand {

    private final VertebrateEntityCommands commands;

    private final PhotoCommand photos;

    VertebrateCommandImpl(VertebrateEntityCommands commands, PhotoCommand photos) {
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
