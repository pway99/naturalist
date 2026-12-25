package com.naturalist.arachnids;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;


/**
 * Describes the ranks a {@link ArachnidRanksToDescribe} names, when it is requested. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class ArachnidDescriptionWorker {

    private final ArachnidCommand.DescriptionCommand descriptions;

    ArachnidDescriptionWorker(DomainEvents events, ArachnidCommand.DescriptionCommand descriptions) {
        this.descriptions = descriptions;
        events.onRequest(ArachnidRanksToDescribe.class, this::describe);
    }

    private void describe(ArachnidRanksToDescribe request) {
        descriptions.describe(request.ranks());
    }
}
