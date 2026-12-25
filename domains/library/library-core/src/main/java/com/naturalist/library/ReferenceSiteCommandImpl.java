package com.naturalist.library;

import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;


@DomainService
class ReferenceSiteCommandImpl implements LibraryCommand.ReferenceSiteCommand {

    private static final Observer observer = Observer.forClass(ReferenceSiteCommandImpl.class);

    private final ReferenceSiteRepository repository;

    ReferenceSiteCommandImpl(ReferenceSiteRepository repository) {
        this.repository = repository;
    }

    @Override
    public ReferenceSite add(ReferenceSiteHost host) {
        MethodObserver methodObserver = observer.forMethod("add");
        methodObserver.arguments(i -> i
                .namedValue(host, "host"))
                .throwWhenInvalid();
        ReferenceSite site = ReferenceSite.of(host);
        methodObserver.state(s -> s
                .namedEntity(site, "site"))
                .throwWhenInvalid();
        try {
            repository.insert(site);
        } catch (UniqueConstraintException e) {
            methodObserver.refused("hostNotListed")
                    .throwWhenInvalid(ReferenceSiteListedException::new);
        }
        return site;
    }

    @Override
    public void remove(ReferenceSiteId id) {
        observer.arguments("remove", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        repository.delete(id);
    }
}
