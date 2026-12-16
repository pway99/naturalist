package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ecology.SightingId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * What one naturalist has seen in one zone, from their own sightings there only: every participant with the number
 * of sightings it took part in, and every pair seen interacting with the number of sightings that recorded it.
 *
 * @param zone         the zone
 * @param participants by sightings, most first, then by {@link PairSeen#REF_ORDER}
 * @param pairs        by sightings, most first, then by {@code first} and {@code second} in {@link PairSeen#REF_ORDER}
 */
public record ZoneSightings(ZoneId zone, List<ParticipantSeen> participants, List<PairSeen> pairs)
        implements ReadModel {

    private static final Observer observer = Observer.forClass(ZoneSightings.class);

    private static final Comparator<ParticipantSeen> PARTICIPANT_ORDER = Comparator
            .comparing(ParticipantSeen::sightings, Comparator.reverseOrder())
            .thenComparing(ParticipantSeen::ref, PairSeen.REF_ORDER);

    private static final Comparator<PairSeen> PAIR_ORDER = Comparator
            .comparing(PairSeen::sightings, Comparator.reverseOrder())
            .thenComparing(PairSeen::first, PairSeen.REF_ORDER)
            .thenComparing(PairSeen::second, PairSeen.REF_ORDER);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(zone, "zone")
                .valueObjectCollection(participants, "participants")
                .valueObjectCollection(pairs, "pairs")
                .isTrue(pairEndsAreParticipants(), "pairEndsAreParticipants");
    }

    /** Every pair's two ends are among the participants: a pair is two participants seen interacting. */
    private boolean pairEndsAreParticipants() {
        if (participants == null || pairs == null) {
            return true;
        }
        Set<EntityRef> refs = participants.stream()
                .filter(Objects::nonNull)
                .map(ParticipantSeen::ref)
                .collect(Collectors.toSet());
        return pairs.stream()
                .filter(Objects::nonNull)
                .allMatch(pair -> refs.contains(pair.first()) && refs.contains(pair.second()));
    }

    /**
     * Folds one naturalist's sightings in the zone into its summary, the one fold both adapters share. A participant
     * counts once per sighting it is in; a pair is unordered, and counts once per sighting with any interaction between
     * the two, and once per sighting for each kind. A null sighting's set or list, or an element that breaks its rules,
     * is counted at WARN and left out of the fold.
     *
     * @param zone         the zone the sightings are in
     * @param participants each sighting's distinct participants
     * @param interactions each sighting's interactions; a sighting with none may be absent
     */
    public static ZoneSightings fold(ZoneId zone, Map<SightingId, Set<EntityRef>> participants,
                                     Map<SightingId, List<Interaction>> interactions) {
        MethodObserver methodObserver = observer.forMethod("fold");
        methodObserver.arguments(i -> i
                .entityId(zone, "zone")
                .notNull(participants, "participants")
                .notNull(interactions, "interactions"))
                .throwWhenInvalid();
        Map<EntityRef, Integer> seen = new HashMap<>();
        participants.values().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, refs) -> s.notNull(refs, "sightingParticipants")))
                .forEach(refs -> refs.stream()
                        .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "participant")))
                        .forEach(ref -> seen.merge(ref, 1, Integer::sum)));
        List<ParticipantSeen> participantsSeen = new ArrayList<>();
        seen.forEach((ref, count) -> participantsSeen.add(new ParticipantSeen(ref, count)));
        participantsSeen.sort(PARTICIPANT_ORDER);

        Map<List<EntityRef>, Integer> pairSightings = new HashMap<>();
        Map<List<EntityRef>, Map<InteractionKind, Integer>> pairKinds = new HashMap<>();
        interactions.values().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, recorded) -> s
                        .notNull(recorded, "sightingInteractions")))
                .forEach(recorded -> {
                    Set<List<EntityRef>> pairsInSighting = new HashSet<>();
                    Set<List<Object>> kindsInSighting = new HashSet<>();
                    List<Interaction> usable = recorded.stream()
                            .filter(methodObserver.validArguments(Level.WARN, (s, interaction) -> s
                                    .valueObject(interaction, "interaction")))
                            .toList();
                    for (Interaction interaction : usable) {
                        List<EntityRef> pair = unordered(interaction.subject(), interaction.object());
                        if (pairsInSighting.add(pair)) {
                            pairSightings.merge(pair, 1, Integer::sum);
                        }
                        if (kindsInSighting.add(List.of(pair, interaction.kind()))) {
                            pairKinds.computeIfAbsent(pair, key -> new EnumMap<>(InteractionKind.class))
                                    .merge(interaction.kind(), 1, Integer::sum);
                        }
                    }
                });
        List<PairSeen> pairsSeen = new ArrayList<>();
        pairSightings.forEach((pair, count) ->
                pairsSeen.add(new PairSeen(pair.get(0), pair.get(1), Map.copyOf(pairKinds.get(pair)), count)));
        pairsSeen.sort(PAIR_ORDER);
        return new ZoneSightings(zone, List.copyOf(participantsSeen), List.copyOf(pairsSeen));
    }

    private static List<EntityRef> unordered(EntityRef one, EntityRef other) {
        return PairSeen.REF_ORDER.compare(one, other) <= 0 ? List.of(one, other) : List.of(other, one);
    }
}
