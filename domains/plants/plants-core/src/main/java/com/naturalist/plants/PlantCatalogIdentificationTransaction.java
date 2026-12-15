package com.naturalist.plants;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Persists a {@link PlantCatalogIdentification} as a unit: the new ranks top-down, so each one's parent is
 * already written when it is inserted, then the observation, then the photo that references it.
 *
 * <p>The observation is written through its entity command like every other row. In the rdbms adapter that
 * insert spans several tables and runs in {@code PlantObservationTransaction}, whose {@code @Transactional}
 * (default propagation, {@code REQUIRED}) joins the transaction {@link #execute} opens, so the observation's
 * rows commit or roll back with the ranks and the photo.
 *
 * <p>It reads nothing. Which ranks are new is decided before the aggregate is built, by one batched existence
 * read in the receiver, so every rank here is an {@code insert}, and a rank catalogued since then is refused by
 * its key rather than overwritten.
 *
 * <p>Writes through the {@link PlantEntityCommands} bundle, not {@link PlantCommand}, so a use case
 * composed into the command namespace can depend on this transaction without a constructor cycle.
 */
@DomainService
class PlantCatalogIdentificationTransaction extends Transaction<PlantCatalogIdentification> {

    private final PlantEntityCommands commands;

    PlantCatalogIdentificationTransaction(PlantEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    protected void doExecute(PlantCatalogIdentification identification) {
        if (identification.newOrder() != null) {
            commands.orders().insert(identification.newOrder());
        }
        if (identification.newFamily() != null) {
            commands.families().insert(identification.newFamily());
        }
        if (identification.newGenus() != null) {
            commands.genera().insert(identification.newGenus());
        }
        if (identification.newSpecies() != null) {
            commands.species().insert(identification.newSpecies());
        }
        if (identification.observation() != null && identification.image() != null) {
            commands.observations().insert(identification.observation());
            commands.images().insert(identification.image());
        }
    }
}
