package com.naturalist.insects;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Describes the ranks an {@link InsectRanksToDescribe} event names, when the event is published. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class InsectDescriptionWorker {

    private final InsectCommand.DescriptionCommand descriptions;

    InsectDescriptionWorker(DomainEvents events, InsectCommand.DescriptionCommand descriptions) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(descriptions, "descriptions");
        this.descriptions = descriptions;
        events.subscribe(InsectRanksToDescribe.class, this::describe);
    }

    private void describe(InsectRanksToDescribe event) {
        descriptions.describe(event.ranks());
    }
}
