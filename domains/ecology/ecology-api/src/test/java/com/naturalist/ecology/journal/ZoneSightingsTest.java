package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static com.naturalist.ecology.journal.JournalFixtures.WASP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class ZoneSightingsTest {

    private static final Observer observer = Observer.forClass(ZoneSightingsTest.class);

    private static final ZoneId ZONE = ZoneId.of(UUID.fromString("019b1beb-d901-7ad3-b8dc-75b4353ceaf1"));

    private final SightingId one = SightingId.create();
    private final SightingId two = SightingId.create();
    private final SightingId three = SightingId.create();

    @Test
    void fold_countsEachParticipantOncePerSighting() {
        ZoneSightings summary = ZoneSightings.fold(ZONE,
                Map.of(one, Set.of(BEE, CLOVER), two, Set.of(BEE), three, Set.of(WASP, BEE)),
                Map.of());

        assertThat(summary.zone()).isEqualTo(ZONE);
        assertThat(summary.participants()).containsExactly(
                new ParticipantSeen(BEE, 3),
                new ParticipantSeen(WASP, 1),
                new ParticipantSeen(CLOVER, 1));
        assertThat(summary.pairs()).isEmpty();
    }

    /** Insects sort before plants, and the clover before the bee would be wrong; either direction is one pair. */
    @Test
    void fold_aPairIsUnordered_andCountsDistinctSightingsPerKind() {
        Map<SightingId, List<Interaction>> interactions = new LinkedHashMap<>();
        interactions.put(one, List.of(new Interaction(BEE, InteractionKind.NECTAR_FROM, CLOVER)));
        interactions.put(two, List.of(
                new Interaction(CLOVER, InteractionKind.VISITS, BEE),
                new Interaction(BEE, InteractionKind.POLLEN_FROM, CLOVER),
                new Interaction(BEE, InteractionKind.NECTAR_FROM, CLOVER),
                new Interaction(CLOVER, InteractionKind.NECTAR_FROM, BEE)));

        ZoneSightings summary = ZoneSightings.fold(ZONE,
                Map.of(one, Set.of(BEE, CLOVER), two, Set.of(BEE, CLOVER)), interactions);

        assertThat(summary.pairs()).containsExactly(new PairSeen(BEE, CLOVER, Map.of(
                InteractionKind.NECTAR_FROM, 2,
                InteractionKind.VISITS, 1,
                InteractionKind.POLLEN_FROM, 1), 2));
    }

    @Test
    void fold_ordersParticipantsAndPairsBySightingsThenRef() {
        Map<SightingId, List<Interaction>> interactions = Map.of(
                one, List.of(new Interaction(WASP, InteractionKind.VISITS, CLOVER)),
                two, List.of(new Interaction(BEE, InteractionKind.VISITS, CLOVER)),
                three, List.of(new Interaction(WASP, InteractionKind.EATS, BEE)));

        ZoneSightings summary = ZoneSightings.fold(ZONE, Map.of(
                one, Set.of(WASP, CLOVER), two, Set.of(BEE, CLOVER), three, Set.of(WASP, BEE)), interactions);

        // every participant twice, every pair once: the ties fall to the reference order (domain, rank, name)
        assertThat(summary.participants()).extracting(ParticipantSeen::ref).containsExactly(BEE, WASP, CLOVER);
        assertThat(summary.pairs()).extracting(PairSeen::first, PairSeen::second).containsExactly(
                tuple(BEE, WASP),
                tuple(BEE, CLOVER),
                tuple(WASP, CLOVER));
    }

    @Test
    void fold_nothingSeen_isEmpty() {
        ZoneSightings summary = ZoneSightings.fold(ZONE, Map.of(), Map.of());

        assertThat(summary.participants()).isEmpty();
        assertThat(summary.pairs()).isEmpty();
        assertThat(JournalFixtures.violations(observer, "empty", summary)).isEmpty();
    }

    @Test
    void fold_nullArguments_refused() {
        assertThatThrownBy(() -> ZoneSightings.fold(null, Map.of(), Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("zone");
        assertThatThrownBy(() -> ZoneSightings.fold(ZONE, null, Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("participants");
        assertThatThrownBy(() -> ZoneSightings.fold(ZONE, Map.of(), null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("interactions");
    }

    @Test
    void pairSeen_firstMustSortBeforeSecond() {
        assertThat(JournalFixtures.violations(observer, "unordered",
                new PairSeen(CLOVER, BEE, Map.of(InteractionKind.VISITS, 1), 1)))
                .containsExactly(".subject.pairOrdered");
        assertThat(JournalFixtures.violations(observer, "same",
                new PairSeen(BEE, BEE, Map.of(InteractionKind.VISITS, 1), 1)))
                .containsExactly(".subject.pairOrdered");
        assertThat(JournalFixtures.violations(observer, "ordered",
                new PairSeen(BEE, CLOVER, Map.of(InteractionKind.VISITS, 1), 1)))
                .isEmpty();
    }

    @Test
    void pairSeen_kindsAreNotEmpty_andEachWithinItsSightings() {
        assertThat(JournalFixtures.violations(observer, "noKinds", new PairSeen(BEE, CLOVER, Map.of(), 1)))
                .containsExactly(".subject.kinds");
        assertThat(JournalFixtures.violations(observer, "kindOverSightings",
                new PairSeen(BEE, CLOVER, Map.of(InteractionKind.VISITS, 2), 1)))
                .containsExactly(".subject.kindsWithinSightings");
        assertThat(JournalFixtures.violations(observer, "kindZero",
                new PairSeen(BEE, CLOVER, Map.of(InteractionKind.VISITS, 0), 1)))
                .containsExactly(".subject.kindsPositive");
    }

    @Test
    void participantSeen_atLeastOneSighting() {
        assertThat(JournalFixtures.violations(observer, "zero", new ParticipantSeen(BEE, 0)))
                .containsExactly(".subject.sightingsPositive");
    }

    /** A null element, or a sighting's missing set or list, is counted and left out; the rest still folds. */
    @Test
    void fold_leavesOutNullElements() {
        Set<EntityRef> withNull = new HashSet<>();
        withNull.add(BEE);
        withNull.add(null);
        Map<SightingId, Set<EntityRef>> participants = new HashMap<>();
        participants.put(one, withNull);
        participants.put(two, null);
        participants.put(three, Set.of(BEE, CLOVER));
        List<Interaction> recorded = new ArrayList<>();
        recorded.add(null);
        recorded.add(new Interaction(BEE, InteractionKind.VISITS, CLOVER));
        Map<SightingId, List<Interaction>> interactions = new HashMap<>();
        interactions.put(one, null);
        interactions.put(three, recorded);

        ZoneSightings summary = ZoneSightings.fold(ZONE, participants, interactions);

        assertThat(summary.participants()).containsExactly(new ParticipantSeen(BEE, 2), new ParticipantSeen(CLOVER, 1));
        assertThat(summary.pairs()).containsExactly(new PairSeen(BEE, CLOVER, Map.of(InteractionKind.VISITS, 1), 1));
    }

    @Test
    void pairSeen_everyKindIsNamed() {
        Map<InteractionKind, Integer> kinds = new HashMap<>();
        kinds.put(null, 1);

        assertThat(JournalFixtures.violations(observer, "unnamedKind", new PairSeen(BEE, CLOVER, kinds, 1)))
                .containsExactly(".subject.kindsNamed");
        assertThat(JournalFixtures.violations(observer, "namedKind",
                new PairSeen(BEE, CLOVER, new EnumMap<>(Map.of(InteractionKind.VISITS, 1)), 1)))
                .isEmpty();
    }

    @Test
    void zoneSightings_pairEndsAreParticipants() {
        PairSeen pair = new PairSeen(BEE, CLOVER, Map.of(InteractionKind.VISITS, 1), 1);

        assertThat(JournalFixtures.violations(observer, "endMissing",
                new ZoneSightings(ZONE, List.of(new ParticipantSeen(BEE, 1)), List.of(pair))))
                .containsExactly(".subject.pairEndsAreParticipants");
        assertThat(JournalFixtures.violations(observer, "endsPresent", new ZoneSightings(ZONE,
                List.of(new ParticipantSeen(BEE, 1), new ParticipantSeen(CLOVER, 1)), List.of(pair))))
                .isEmpty();
    }
}
