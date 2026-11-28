package com.naturalist.library;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class LibraryCommandImpl implements LibraryCommand {

    private final CitationCommand citationCommand;
    private final CitationAssociationCommand citationAssociationCommand;
    private final CitationAttributionTransaction citationAttributionTransaction;

    LibraryCommandImpl(CitationCommand citationCommand,
                       CitationAssociationCommand citationAssociationCommand,
                       CitationAttributionTransaction citationAttributionTransaction) {
        this.citationCommand = Objects.requireNonNull(citationCommand, "citationCommand");
        this.citationAssociationCommand = Objects.requireNonNull(citationAssociationCommand, "citationAssociationCommand");
        this.citationAttributionTransaction = Objects.requireNonNull(citationAttributionTransaction, "citationAttributionTransaction");
    }

    @Override
    public CitationCommand citations() {
        return citationCommand;
    }

    @Override
    public CitationAssociationCommand citationAssociations() {
        return citationAssociationCommand;
    }

    @Override
    public void attributeCitation(CitationAttribution attribution) {
        citationAttributionTransaction.execute(attribution);
    }
}
