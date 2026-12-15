package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A naturalist's private record of what they saw at one time: one or more participants, and the
 * interactions among them (none, for a sighting of one organism). Owned by {@code observedBy}.
 */
public record Sighting(
        SightingId id,
        NaturalistName observedBy,
        List<Participant> participants,
        List<Interaction> interactions,
        Instant observedOn,
        @Nullable ZoneId zone,
        @Nullable SubZoneName subZone,
        @Nullable GridCell area,
        @Nullable String notes,
        @Nullable Identification identification
) implements Entity<SightingId> {

    /** The longest free-text note a sighting may carry. */
    public static final int MAX_NOTES_LENGTH = 2000;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> rulesAwaitingIdentified(i
                .notEmpty(participants, "participantsNotEmpty"));
    }

    /**
     * Every rule of a sighting but {@code participantsNotEmpty}: what a sighting still to gain the participant a
     * photo is being identified as must already keep, so a mistake is refused before an identification is spent.
     */
    public Consumer<Constraints> invariantsAwaitingIdentified() {
        return this::rulesAwaitingIdentified;
    }

    private Constraints rulesAwaitingIdentified(Constraints i) {
        return i
                .entityId(id, "id")
                .identifier(observedBy, "observedBy")
                .noNullElements(participants, "participants")
                .valueObjectCollection(participants, "participants")
                .noNullElements(interactions, "interactions")
                .valueObjectCollection(interactions, "interactions")
                .notNull(observedOn, "observedOn")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .valueObjectOrNull(area, "area")
                .valueObjectOrNull(identification, "identification")
                .whenNotNull(notes, c -> c.maxLength(notes, MAX_NOTES_LENGTH, "notes"))
                .isTrue(participantsDistinct(), "participantsDistinct")
                .isTrue(interactionEndsAreParticipants(), "interactionEndsAreParticipants")
                .isTrue(subZoneHasZone(), "subZoneHasZone");
    }

    private boolean participantsDistinct() {
        if (participants == null) {
            return true;
        }
        Set<EntityRef> seen = new HashSet<>();
        for (Participant participant : participants) {
            if (participant != null && !seen.add(participant.subject())) {
                return false;
            }
        }
        return true;
    }

    private boolean interactionEndsAreParticipants() {
        if (participants == null || interactions == null) {
            return true;
        }
        Set<EntityRef> subjects = new HashSet<>();
        for (Participant participant : participants) {
            if (participant != null) {
                subjects.add(participant.subject());
            }
        }
        for (Interaction interaction : interactions) {
            if (interaction != null
                    && !(subjects.contains(interaction.subject()) && subjects.contains(interaction.object()))) {
                return false;
            }
        }
        return true;
    }

    private boolean subZoneHasZone() {
        return subZone == null || zone != null;
    }

    public Sighting withParticipants(List<Participant> participants) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withInteractions(List<Interaction> interactions) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withObservedOn(Instant observedOn) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withZone(@Nullable ZoneId zone) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withSubZone(@Nullable SubZoneName subZone) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withArea(@Nullable GridCell area) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withNotes(@Nullable String notes) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }

    public Sighting withIdentification(@Nullable Identification identification) {
        return new Sighting(id, observedBy, participants, interactions, observedOn, zone, subZone, area, notes,
                identification);
    }
}
