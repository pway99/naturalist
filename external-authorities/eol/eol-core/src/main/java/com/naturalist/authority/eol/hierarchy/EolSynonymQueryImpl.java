package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.SynonymCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.Set;

@DomainService
class EolSynonymQueryImpl
        extends AbstractEntityQuery<
        EolSynonymName,
        EolSynonym,
        SynonymCollection,
        EolHierarchyRepository.SynonymRepository>
        implements EolHierarchyQuery.SynonymQuery {

    EolSynonymQueryImpl(EolHierarchyRepository.SynonymRepository repository) {
        super(repository);
    }

    @Override
    public SynonymCollection findByNameSet(Set<EolSynonymName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return SynonymCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Page<EolSynonym> forTaxon(EolTaxonName taxon, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("forTaxon");
        methodObserver.arguments(i -> i
                .entityName(taxon, "taxon")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Page<EolSynonym> synonymRows = repository().getByAcceptedTaxon(taxon, request);
        return methodObserver.state(s -> s.valueObject(synonymRows, "synonymPage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(synonymRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "synonym"))))
                .otherwise(() -> Pages.empty(request));
    }
}
