package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Entity;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * A timed watch of one target (usually a plant or a patch) and what came to it. An empty {@code found} means
 * "watched, saw nothing", and that is data. Owned by {@code observedBy}.
 */
public record Watch(
        WatchId id,
        NaturalistName observedBy,
        Participant target,
        Instant startedOn,
        Duration duration,
        List<Found> found,
        @Nullable ZoneName zone,
        @Nullable SubZoneName subZone,
        @Nullable GridCell area,
        @Nullable String notes
) implements Entity<WatchId> {

    /** The shortest watch the log accepts. */
    public static final Duration MIN_DURATION = Duration.ofMinutes(1);

    /** The longest watch the log accepts. */
    public static final Duration MAX_DURATION = Duration.ofHours(4);

    /** The longest free-text note a watch may carry. */
    public static final int MAX_NOTES_LENGTH = 2000;

    /** One kind of visitor seen during a watch, how it met the target, and how many. */
    public record Found(EntityRef subject, InteractionKind kind, Integer count) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(subject, "subject")
                    .notNull(kind, "kind")
                    .atLeast(count, 1, "countPositive");
        }
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(observedBy, "observedBy")
                .valueObject(target, "target")
                .notNull(startedOn, "startedOn")
                .inRange(duration, MIN_DURATION, MAX_DURATION, "durationInRange")
                .noNullElements(found, "found")
                .valueObjectCollection(found, "found")
                .entityNameOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .valueObjectOrNull(area, "area")
                .whenNotNull(notes, c -> c.maxLength(notes, MAX_NOTES_LENGTH, "notes"))
                .isTrue(targetNotFound(), "targetNotFound")
                .isTrue(subZoneHasZone(), "subZoneHasZone");
    }

    private boolean targetNotFound() {
        if (target == null || found == null) {
            return true;
        }
        for (Found each : found) {
            if (each != null && each.subject() != null && each.subject().equals(target.subject())) {
                return false;
            }
        }
        return true;
    }

    private boolean subZoneHasZone() {
        return subZone == null || zone != null;
    }

    public Watch withTarget(Participant target) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withStartedOn(Instant startedOn) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withDuration(Duration duration) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withFound(List<Found> found) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withZone(@Nullable ZoneName zone) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withSubZone(@Nullable SubZoneName subZone) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withArea(@Nullable GridCell area) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }

    public Watch withNotes(@Nullable String notes) {
        return new Watch(id, observedBy, target, startedOn, duration, found, zone, subZone, area, notes);
    }
}
