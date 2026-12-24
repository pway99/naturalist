package com.naturalist.insects.lifestage;

import com.naturalist.infrastructure.DomainService;


@DomainService
class InsectLifeStageQueryImpl implements InsectLifeStageQuery {

    private final LifeStageEntityQuery lifeStageEntityQuery;

    InsectLifeStageQueryImpl(LifeStageEntityQuery lifeStageEntityQuery) {
        this.lifeStageEntityQuery = lifeStageEntityQuery;
    }

    @Override
    public LifeStageEntityQuery lifeStages() {
        return lifeStageEntityQuery;
    }
}