package com.naturalist.clades;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

/**
 * Writes whole clades through {@link CladeSaveTransaction}, which checks the rules and writes both entities, then
 * announces the change as {@link CladesChanged}.
 */
@DomainService
class CladeCommandImpl implements CladeCommand {

    private static final Observer observer = Observer.forClass(CladeCommandImpl.class);

    private final CladeSaveTransaction saveTransaction;
    private final DomainEvents events;

    CladeCommandImpl(CladeSaveTransaction saveTransaction, DomainEvents events) {
        this.saveTransaction = saveTransaction;
        this.events = events;
    }

    @Override
    public void save(Clade clade) {
        observer.arguments("save", i -> i
                .aggregate(clade, "clade"))
                .throwWhenInvalid();
        saveTransaction.execute(clade);
        events.publish(CladesChanged.of(clade.info().name()));
    }
}
