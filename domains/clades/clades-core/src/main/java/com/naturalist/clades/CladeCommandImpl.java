package com.naturalist.clades;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/** Writes whole clades through {@link CladeSaveTransaction}, which checks the rules and writes both entities. */
@DomainService
class CladeCommandImpl implements CladeCommand {

    private final CladeSaveTransaction saveTransaction;

    CladeCommandImpl(CladeSaveTransaction saveTransaction) {
        this.saveTransaction = Objects.requireNonNull(saveTransaction, "saveTransaction");
    }

    @Override
    public void save(Clade clade) {
        saveTransaction.execute(clade);
    }
}
