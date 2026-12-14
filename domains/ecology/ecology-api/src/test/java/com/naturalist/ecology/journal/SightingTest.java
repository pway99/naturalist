package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static com.naturalist.ecology.journal.JournalFixtures.WASP;
import static org.assertj.core.api.Assertions.assertThat;

class SightingTest {

    private static final Observer observer = Observer.forClass(SightingTest.class);

    private static Sighting sighting(List<Participant> participants, List<Interaction> interactions) {
        return new Sighting(SightingId.create(), NaturalistName.of("pat"), participants, interactions,
                Instant.parse("2026-07-01T12:00:00Z"), null, null, null, null, null);
    }

    private static Sighting valid() {
        return sighting(
                List.of(new Participant(BEE, 2, "adult"), new Participant(CLOVER, null, null)),
                List.of(new Interaction(BEE, InteractionKind.NECTAR_FROM, CLOVER)));
    }

    @Test
    void valid_hasNoViolations() {
        assertThat(JournalFixtures.violations(observer, "valid_hasNoViolations", valid())).isEmpty();
    }

    @Test
    void aSightingOfOneOrganism_hasNoInteractions() {
        Sighting one = sighting(List.of(new Participant(BEE, null, null)), List.of());
        assertThat(JournalFixtures.violations(observer, "aSightingOfOneOrganism_hasNoInteractions", one)).isEmpty();
    }

    @Test
    void noParticipants_isRefused() {
        assertThat(JournalFixtures.violations(observer, "noParticipants_isRefused", sighting(List.of(), List.of())))
                .containsExactly(".subject.participantsNotEmpty");
    }

    @Test
    void sameSubjectTwice_isRefused() {
        Sighting twice = sighting(List.of(new Participant(BEE, 1, null), new Participant(BEE, 2, null)), List.of());
        assertThat(JournalFixtures.violations(observer, "sameSubjectTwice_isRefused", twice))
                .containsExactly(".subject.participantsDistinct");
    }

    @Test
    void interactionEndOutsideTheParticipants_isRefused() {
        Sighting stray = valid().withInteractions(List.of(new Interaction(BEE, InteractionKind.PREYS_ON, WASP)));
        assertThat(JournalFixtures.violations(observer, "interactionEndOutsideTheParticipants_isRefused", stray))
                .containsExactly(".subject.interactionEndsAreParticipants");
    }

    @Test
    void interactionWithItself_isRefused() {
        Sighting self = valid().withInteractions(List.of(new Interaction(BEE, InteractionKind.VISITS, BEE)));
        assertThat(JournalFixtures.violations(observer, "interactionWithItself_isRefused", self))
                .containsExactly(".subject.interactions.[0].interactionEndsDiffer");
    }

    @Test
    void subZoneWithoutZone_isRefused() {
        Sighting sub = valid().withSubZone(SubZoneName.of("north-end"));
        assertThat(JournalFixtures.violations(observer, "subZoneWithoutZone_isRefused", sub))
                .containsExactly(".subject.subZoneHasZone");
    }

    @Test
    void subZoneWithZone_isAccepted() {
        Sighting sub = valid().withZone(ZoneName.of("backyard-garden")).withSubZone(SubZoneName.of("north-end"));
        assertThat(JournalFixtures.violations(observer, "subZoneWithZone_isAccepted", sub)).isEmpty();
    }

    @Test
    void countZero_isRefused() {
        Sighting zero = valid().withParticipants(
                List.of(new Participant(BEE, 0, null), new Participant(CLOVER, null, null)));
        assertThat(JournalFixtures.violations(observer, "countZero_isRefused", zero))
                .containsExactly(".subject.participants.[0].countPositive");
    }

    @Test
    void notesOfTwoThousandAndOneCharacters_areRefused() {
        assertThat(JournalFixtures.violations(observer, "notes_2001", valid().withNotes("x".repeat(2001))))
                .containsExactly(".subject.notes");
        assertThat(JournalFixtures.violations(observer, "notes_2000", valid().withNotes("x".repeat(2000)))).isEmpty();
    }
}
