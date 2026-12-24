package com.naturalist.library;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class ReferenceSiteQueryImpl implements ReferenceSiteQuery {

    private final ReferenceSiteRepository repository;

    ReferenceSiteQueryImpl(ReferenceSiteRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public ReferenceSiteCollection all() {
        return ReferenceSiteCollection.of(repository.getAll());
    }
}
