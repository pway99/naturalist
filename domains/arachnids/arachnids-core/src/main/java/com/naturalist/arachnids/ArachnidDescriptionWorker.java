package com.naturalist.arachnids;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Describes the ranks a {@link ArachnidRanksToDescribe} event names, when the event is published. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class ArachnidDescriptionWorker {

    private final ArachnidCommand.DescriptionCommand descriptions;

    ArachnidDescriptionWorker(DomainEvents events, ArachnidCommand.DescriptionCommand descriptions) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(descriptions, "descriptions");
        this.descriptions = descriptions;
        events.subscribe(ArachnidRanksToDescribe.class, this::describe);
    }

    private void describe(ArachnidRanksToDescribe event) {
        descriptions.describe(event.ranks());
    }
}
