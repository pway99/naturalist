package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.traits.EolTraitEntityCollections.ResourceCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.infrastructure.DomainService;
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
        return Pages.validRows(methodObserver, request, repository().getPage(request), "resource");
    }
}
