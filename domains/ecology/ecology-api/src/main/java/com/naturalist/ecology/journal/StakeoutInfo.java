package com.naturalist.ecology.journal;

import com.naturalist.ddd.AggregateRoot;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * The root entity of a {@link Stakeout}: what the stakeout itself is. A timed watch of one target (an organism or a
 * zone), when and where, for how long, and what the naturalist noted. What came to the organism, or was spotted in
 * the zone, is the aggregate's list of {@link StakeoutFind}s. Owned by {@code observedBy}.
 */
@AggregateRoot
public record StakeoutInfo(
        StakeoutId id,
        NaturalistName observedBy,
        StakeoutTarget target,
        Instant startedOn,
        Duration duration,
        @Nullable ZoneId zone,
        @Nullable SubZoneName subZone,
        @Nullable GridCell area,
        @Nullable String notes
) implements Entity<StakeoutId> {

    /** The shortest stakeout the journal accepts. */
    public static final Duration MIN_DURATION = Duration.ofMinutes(1);

    /** The longest stakeout the journal accepts. */
    public static final Duration MAX_DURATION = Duration.ofHours(4);

    /** The longest free-text note a stakeout may carry. */
    public static final int MAX_NOTES_LENGTH = 2000;

    /**
     * A new root of an organism's stakeout, with a new id. The finds are the aggregate's: build them with
     * {@link StakeoutFind#of} on this info's id.
     */
    public static StakeoutInfo of(NaturalistName observedBy, Participant target, Instant startedOn, Duration duration,
                                  @Nullable ZoneId zone, @Nullable SubZoneName subZone, @Nullable GridCell area,
                                  @Nullable String notes) {
        return new StakeoutInfo(StakeoutId.create(), observedBy, new StakeoutTarget.OfOrganism(target), startedOn,
                duration, zone, subZone, area, notes);
    }

    /**
     * A new root of a zone's stakeout, with a new id. The finds are the aggregate's: build them with
     * {@link StakeoutFind#spotted} on this info's id.
     */
    public static StakeoutInfo ofZone(NaturalistName observedBy, Instant startedOn, Duration duration, ZoneId zone,
                                      @Nullable SubZoneName subZone, @Nullable String notes) {
        return new StakeoutInfo(StakeoutId.create(), observedBy, new StakeoutTarget.OfZone(), startedOn, duration,
                zone, subZone, null, notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(observedBy, "observedBy")
                .valueObject(target, "target")
                .notNull(startedOn, "startedOn")
                .inRange(duration, MIN_DURATION, MAX_DURATION, "durationInRange")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .valueObjectOrNull(area, "area")
                .whenNotNull(notes, c -> c.maxLength(notes, MAX_NOTES_LENGTH, "notes"))
                .isTrue(subZoneHasZone(), "subZoneHasZone")
                .isTrue(watchedZoneGiven(), "watchedZoneGiven");
    }

    private boolean subZoneHasZone() {
        return subZone == null || zone != null;
    }

    private boolean watchedZoneGiven() {
        return !(target instanceof StakeoutTarget.OfZone) || zone != null;
    }

    public StakeoutInfo withTarget(StakeoutTarget target) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withStartedOn(Instant startedOn) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withDuration(Duration duration) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withZone(@Nullable ZoneId zone) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withSubZone(@Nullable SubZoneName subZone) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withArea(@Nullable GridCell area) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }

    public StakeoutInfo withNotes(@Nullable String notes) {
        return new StakeoutInfo(id, observedBy, target, startedOn, duration, zone, subZone, area, notes);
    }
}
