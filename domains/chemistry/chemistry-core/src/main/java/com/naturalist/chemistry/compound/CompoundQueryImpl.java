package com.naturalist.chemistry.compound;

import com.naturalist.infrastructure.DomainService;


@DomainService
class CompoundQueryImpl implements CompoundQuery {

    private final CompoundEntityQuery compoundEntityQuery;
    private final DepictionQuery depictionQuery;

    CompoundQueryImpl(CompoundEntityQuery compoundEntityQuery, DepictionQuery depictionQuery) {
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
