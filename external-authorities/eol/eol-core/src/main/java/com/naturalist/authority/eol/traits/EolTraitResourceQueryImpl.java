package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.traits.EolTraitEntityCollections.ResourceCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.Set;

@DomainService
class EolTraitResourceQueryImpl
        extends AbstractEntityQuery<EolResourceName, EolResource, ResourceCollection, EolTraitRepository.ResourceRepository>
        implements EolTraitQuery.ResourceQuery {

    EolTraitResourceQueryImpl(EolTraitRepository.ResourceRepository repository) {
        super(repository);
    }

    @Override
    public ResourceCollection findByNameSet(Set<EolResourceName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ResourceCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Page<EolResource> all(PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("all");
        methodObserver.arguments(i -> i
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Page<EolResource> resourceRows = repository().getPage(request);
        return methodObserver.state(s -> s.valueObject(resourceRows, "resourcePage"))
                .observe(Level.WARN)
                .whenValid(() -> Pages.validRows(resourceRows,
                        methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "resource"))))
                .otherwise(() -> Pages.empty(request));
    }
}
