package com.naturalist.arachnids;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Persists an {@link ArachnidCatalogIdentification} as a unit: the new ranks top-down, so each one's parent is
 * already written when it is inserted, then the observation, then the photo that references it.
 *
 * <p>It reads nothing. Which ranks are new is decided before the aggregate is built, by one batched existence
 * read in the receiver, so every rank here is an {@code insert}, and a rank catalogued since then is refused by
 * its key rather than overwritten.
 *
 * <p>Writes through the {@link ArachnidEntityCommands} bundle, not {@link ArachnidCommand}, so a use case
 * composed into the command namespace can depend on this transaction without a constructor cycle.
 */
@DomainService
class ArachnidCatalogIdentificationTransaction extends Transaction<ArachnidCatalogIdentification> {

    private final ArachnidEntityCommands commands;

    ArachnidCatalogIdentificationTransaction(ArachnidEntityCommands commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = commands;
    }

    @Override
    protected void doExecute(ArachnidCatalogIdentification identification) {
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
