package com.naturalist.ecology.journal;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Map;
import java.util.function.Consumer;

/**
 * The {@link Conditions} of a page of journal entries, by entry id. An entry the lookup knows nothing about is
 * absent from the maps and reads as {@link Conditions#none()}.
 *
 * @param sightings the conditions of each sighting that has any
 * @param stakeouts the conditions of each stakeout that has any
 */
public record JournalConditions(
        Map<SightingId, Conditions> sightings,
        Map<StakeoutId, Conditions> stakeouts
) implements ReadModel {

    private static final Observer observer = Observer.forClass(JournalConditions.class);

    /** The conditions of the sighting, or {@link Conditions#none()} when it has none. */
    public Conditions of(SightingId id) {
        MethodObserver methodObserver = observer.forMethod("of");
        if (methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .observe(Level.WARN).isNotValid()) {
            return Conditions.none();
        }
        if (methodObserver.state(i -> i
                .notNull(sightings, "sightings"))
                .observe(Level.WARN).isNotValid()) {
            return Conditions.none();
        }
        Conditions found = sightings.get(id);
        return found == null ? Conditions.none() : found;
    }

    /** The conditions of the stakeout, or {@link Conditions#none()} when it has none. */
    public Conditions of(StakeoutId id) {
        MethodObserver methodObserver = observer.forMethod("of");
        if (methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .observe(Level.WARN).isNotValid()) {
            return Conditions.none();
        }
        if (methodObserver.state(i -> i
                .notNull(stakeouts, "stakeouts"))
                .observe(Level.WARN).isNotValid()) {
            return Conditions.none();
        }
        Conditions found = stakeouts.get(id);
        return found == null ? Conditions.none() : found;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(sightings, "sightings")
                .whenNotNull(sightings, s -> s
                        .entityIdCollection(sightings.keySet(), "sightings")
                        .observableCollection(sightings.values(), "sightings"))
                .notNull(stakeouts, "stakeouts")
                .whenNotNull(stakeouts, s -> s
                        .entityIdCollection(stakeouts.keySet(), "stakeouts")
                        .observableCollection(stakeouts.values(), "stakeouts"));
    }
}
