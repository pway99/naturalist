package com.naturalist.vertebrates;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;


/**
 * Describes the ranks a {@link VertebrateRanksToDescribe} names, when it is requested. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class VertebrateDescriptionWorker {

    private final VertebrateCommand.DescriptionCommand descriptions;

    VertebrateDescriptionWorker(DomainEvents events, VertebrateCommand.DescriptionCommand descriptions) {
        this.descriptions = descriptions;
        events.onRequest(VertebrateRanksToDescribe.class, this::describe);
    }

    private void describe(VertebrateRanksToDescribe request) {
        descriptions.describe(request.ranks());
    }
}
