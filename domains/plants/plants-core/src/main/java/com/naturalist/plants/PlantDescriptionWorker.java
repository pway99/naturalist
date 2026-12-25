package com.naturalist.plants;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;


/**
 * Describes the ranks a {@link PlantRanksToDescribe} names, when it is requested. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class PlantDescriptionWorker {

    private final PlantCommand.DescriptionCommand descriptions;

    PlantDescriptionWorker(DomainEvents events, PlantCommand.DescriptionCommand descriptions) {
        this.descriptions = descriptions;
        events.onRequest(PlantRanksToDescribe.class, this::describe);
    }

    private void describe(PlantRanksToDescribe request) {
        descriptions.describe(request.ranks());
    }
}
