package com.naturalist.vertebrates.reptile;

import com.naturalist.infrastructure.DomainService;

@DomainService
class ReptileQueryImpl implements ReptileQuery {

    private final VenomQuery venomQuery;
    private final BirthQuery birthQuery;

    ReptileQueryImpl(VenomQuery venomQuery, BirthQuery birthQuery) {
        this.venomQuery = venomQuery;
        this.birthQuery = birthQuery;
    }

    @Override
    public VenomQuery venoms() {
        return venomQuery;
    }

    @Override
    public BirthQuery births() {
        return birthQuery;
    }
}
