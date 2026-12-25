package com.naturalist.insects;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;


/**
 * Describes the ranks an {@link InsectRanksToDescribe} names, when it is requested. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class InsectDescriptionWorker {

    private final InsectCommand.DescriptionCommand descriptions;

    InsectDescriptionWorker(DomainEvents events, InsectCommand.DescriptionCommand descriptions) {
        this.descriptions = descriptions;
        events.onRequest(InsectRanksToDescribe.class, this::describe);
    }

    private void describe(InsectRanksToDescribe request) {
        descriptions.describe(request.ranks());
    }
}
