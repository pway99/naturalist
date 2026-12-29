package com.naturalist.library;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;


@DomainService
class LibraryCommandImpl implements LibraryCommand {

    private static final Observer observer = Observer.forClass(LibraryCommandImpl.class);

    private final CitationCommand citationCommand;
    private final CitationAssociationCommand citationAssociationCommand;
    private final ReferenceSiteCommand referenceSiteCommand;
    private final CitationAttributionTransaction citationAttributionTransaction;

    LibraryCommandImpl(CitationCommand citationCommand,
                       CitationAssociationCommand citationAssociationCommand,
                       ReferenceSiteCommand referenceSiteCommand,
                       CitationAttributionTransaction citationAttributionTransaction) {
        this.citationCommand = citationCommand;
        this.citationAssociationCommand = citationAssociationCommand;
        this.referenceSiteCommand = referenceSiteCommand;
        this.citationAttributionTransaction = citationAttributionTransaction;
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
    public ReferenceSiteCommand referenceSites() {
        return referenceSiteCommand;
    }

    @Override
    public void attributeCitation(CitationAttribution attribution) {
        observer.arguments("attributeCitation", i -> i
                .aggregate(attribution, "attribution"))
                .throwWhenInvalid();
        citationAttributionTransaction.execute(attribution);
    }
}
