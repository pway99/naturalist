package com.naturalist.chemistry.compound;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class CompoundQueryImpl implements CompoundQuery {

    private final CompoundEntityQuery compoundEntityQuery;
    private final DepictionQuery depictionQuery;

    CompoundQueryImpl(CompoundEntityQuery compoundEntityQuery, DepictionQuery depictionQuery) {
        Objects.requireNonNull(compoundEntityQuery, "compoundEntityQuery");
        Objects.requireNonNull(depictionQuery, "depictionQuery");
        this.compoundEntityQuery = compoundEntityQuery;
        this.depictionQuery = depictionQuery;
    }

    @Override
    public CompoundEntityQuery compounds() {
        return compoundEntityQuery;
    }

    @Override
    public DepictionQuery depictions() {
        return depictionQuery;
    }
}
