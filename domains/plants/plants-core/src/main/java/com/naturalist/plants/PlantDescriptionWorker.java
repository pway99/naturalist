package com.naturalist.plants;

import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Describes the ranks a {@link PlantRanksToDescribe} event names, when the event is published. It does not catch: a
 * failing handler is noticed by the event subscription.
 */
@DomainService
class PlantDescriptionWorker {

    private final PlantCommand.DescriptionCommand descriptions;

    PlantDescriptionWorker(DomainEvents events, PlantCommand.DescriptionCommand descriptions) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(descriptions, "descriptions");
        this.descriptions = descriptions;
        events.subscribe(PlantRanksToDescribe.class, this::describe);
    }

    private void describe(PlantRanksToDescribe event) {
        descriptions.describe(event.ranks());
    }
}
