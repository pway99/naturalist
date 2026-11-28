package com.naturalist.insects.lifestage;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

@DomainService
class InsectLifeStageQueryImpl implements InsectLifeStageQuery {

    private final LifeStageEntityQuery lifeStageEntityQuery;

    InsectLifeStageQueryImpl(LifeStageEntityQuery lifeStageEntityQuery) {
        Objects.requireNonNull(lifeStageEntityQuery, "lifeStageEntityQuery");
        this.lifeStageEntityQuery = lifeStageEntityQuery;
    }

    @Override
    public LifeStageEntityQuery lifeStages() {
        return lifeStageEntityQuery;
    }
}