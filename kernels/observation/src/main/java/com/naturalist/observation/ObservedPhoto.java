package com.naturalist.observation;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.RankName;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * A photo an organism domain keeps together with the observation it was taken under: the
 * {@link OrganismObservation} and the {@link OrganismImage} that links to it, written as one unit. A shared journal
 * photo arrives this way once it is approved; the image references the same {@code PhotoId} the journal holds, so
 * nothing is copied.
 *
 * <p>The image must sit under the observation ({@code imageUnderObservation}) and show the observed subject
 * ({@code imageShowsSubject}). Each cross-entity check holds vacuously when a part is missing, which the part's own
 * check reports.
 */
public record ObservedPhoto<IMG_ID extends EntityId, OBS_ID extends EntityId, R extends RankName>(
        OrganismObservation<OBS_ID, R> observation,
        OrganismImage<IMG_ID, OBS_ID, R> image
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(observation, "observation")
                .namedEntity(image, "image")
                .isTrue(imageUnderObservation(), "imageUnderObservation")
                .isTrue(imageShowsSubject(), "imageShowsSubject");
    }

    private boolean imageUnderObservation() {
        return observation == null || image == null || Objects.equals(image.observationId(), observation.id());
    }

    private boolean imageShowsSubject() {
        return observation == null || image == null || Objects.equals(image.parentName(), observation.subject());
    }
}
