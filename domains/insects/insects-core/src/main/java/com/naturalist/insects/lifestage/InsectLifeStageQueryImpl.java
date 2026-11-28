package com.naturalist.insects.lifestage;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

@DomainService
class InsectLifeStageQueryImpl implements InsectLifeStageQuery {

    private static final Observer observer = Observer.forClass(InsectLifeStageQueryImpl.class);

    private final LifeStageEntityQuery lifeStageEntityQuery;

    InsectLifeStageQueryImpl(LifeStageEntityQuery lifeStageEntityQuery) {
        observer.arguments("constructor", i -> i
                .notNull(lifeStageEntityQuery, "lifeStageEntityQuery"))
                .throwWhenInvalid();
        this.lifeStageEntityQuery = lifeStageEntityQuery;
    }

    @Override
    public LifeStageEntityQuery lifeStages() {
        return lifeStageEntityQuery;
    }
}