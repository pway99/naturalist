package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class InsectCommandImpl implements InsectCommand {

    private final InsectEntityCommands commands;

    private final SightingCommand sightings;

    private final PhotoCommand photos;

    private final IdentificationCommand identification;

    InsectCommandImpl(InsectEntityCommands commands, SightingCommand sightings, PhotoCommand photos,
                      IdentificationCommand identification) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(sightings, "sightings");
        Objects.requireNonNull(photos, "photos");
        Objects.requireNonNull(identification, "identification");
        this.commands = commands;
        this.sightings = sightings;
        this.photos = photos;
        this.identification = identification;
    }

    @Override
    public SightingCommand sightings() {
        return sightings;
    }

    @Override
    public PhotoCommand photos() {
        return photos;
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
    public FeatureCommand features() {
        return commands.features();
    }

    @Override
    public FeatureAssignmentCommand featureAssignments() {
        return commands.featureAssignments();
    }

    @Override
    public IdentificationCommand identification() {
        return identification;
    }
}
