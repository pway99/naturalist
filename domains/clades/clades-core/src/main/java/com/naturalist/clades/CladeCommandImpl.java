package com.naturalist.clades;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Writes whole clades through {@link CladeSaveTransaction}, which checks the rules and writes both entities, then
 * announces the change as {@link CladesChanged}.
 */
@DomainService
class CladeCommandImpl implements CladeCommand {

    private final CladeSaveTransaction saveTransaction;
    private final DomainEvents events;

    CladeCommandImpl(CladeSaveTransaction saveTransaction, DomainEvents events) {
        this.saveTransaction = Objects.requireNonNull(saveTransaction, "saveTransaction");
        this.events = Objects.requireNonNull(events, "events");
    }

    @Override
    public void save(Clade clade) {
        saveTransaction.execute(clade);
        events.publish(CladesChanged.of(clade.info().name()));
    }
}
