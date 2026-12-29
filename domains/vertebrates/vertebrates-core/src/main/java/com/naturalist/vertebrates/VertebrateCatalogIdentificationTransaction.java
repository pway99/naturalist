package com.naturalist.vertebrates;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;


/**
 * Persists an {@link VertebrateCatalogIdentification} as a unit: the new ranks top-down, so each one's parent is
 * already written when it is inserted.
 *
 * <p>It reads nothing. Which ranks are new is decided before the aggregate is built, by one batched existence
 * read in the receiver, so every rank here is an {@code insert}, and a rank catalogued since then is refused by
 * its key rather than overwritten.
 *
 * <p>Writes through the {@link VertebrateEntityCommands} bundle, not {@link VertebrateCommand}, so a use case
 * composed into the command namespace can depend on this transaction without a constructor cycle.
 */
@DomainService
class VertebrateCatalogIdentificationTransaction extends Transaction<VertebrateCatalogIdentification> {

    private final VertebrateEntityCommands commands;

    VertebrateCatalogIdentificationTransaction(VertebrateEntityCommands commands) {
        this.commands = commands;
    }

    @Override
    protected void doExecute(VertebrateCatalogIdentification identification) {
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
    }
}
