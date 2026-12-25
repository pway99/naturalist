package com.naturalist.authority.eol.traits;

import com.naturalist.infrastructure.DomainService;


@DomainService
class EolTraitQueryImpl implements EolTraitQuery {

    private final PageTraitsQuery pageTraitsQuery;
    private final TraitQuery traitQuery;
    private final TermQuery termQuery;
    private final ResourceQuery resourceQuery;
    private final ReleaseQuery releaseQuery;

    EolTraitQueryImpl(PageTraitsQuery pageTraitsQuery, TraitQuery traitQuery, TermQuery termQuery,
                      ResourceQuery resourceQuery, ReleaseQuery releaseQuery) {
        this.pageTraitsQuery = pageTraitsQuery;
        this.traitQuery = traitQuery;
        this.termQuery = termQuery;
        this.resourceQuery = resourceQuery;
        this.releaseQuery = releaseQuery;
    }

    @Override
    public PageTraitsQuery pageTraits() {
        return pageTraitsQuery;
    }

    @Override
    public TraitQuery traits() {
        return traitQuery;
    }

    @Override
    public TermQuery terms() {
        return termQuery;
    }

    @Override
    public ResourceQuery resources() {
        return resourceQuery;
    }

    @Override
    public ReleaseQuery releases() {
        return releaseQuery;
    }
}
