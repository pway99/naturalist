package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;

class StakeoutTest {

    private static final Observer observer = Observer.forClass(StakeoutTest.class);

    private static StakeoutInfo info(Duration duration) {
        return StakeoutInfo.of(NaturalistName.of("pat"), new Participant(CLOVER, null, null),
                Instant.parse("2026-07-01T12:00:00Z"), duration, null, null, null, null);
    }

    private static Stakeout stakeout(Duration duration) {
        return Stakeout.of(info(duration), List.of());
    }

    private static StakeoutInfo zoneInfo(ZoneId zone) {
        return StakeoutInfo.ofZone(NaturalistName.of("pat"), Instant.parse("2026-07-01T12:00:00Z"),
                Duration.ofMinutes(10), zone, null, null);
    }

    private static Stakeout zoneStakeout(StakeoutInfo info, StakeoutFind... finds) {
        return Stakeout.of(info, List.of(finds));
    }

    private static List<String> violationsOfSpotted(String method, EntityRef subject, String words,
                                                    LookedWhere where, Integer count) {
        StakeoutInfo info = zoneInfo(ZoneId.create());
        return JournalFixtures.violations(observer, method,
                zoneStakeout(info, StakeoutFind.spotted(info.id(), subject, words, where, count)));
    }

    @Test
    void valid_hasNoViolations() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(StakeoutFind.of(info.id(), BEE, InteractionKind.NECTAR_FROM, 3)));
        assertThat(JournalFixtures.violations(observer, "valid_hasNoViolations", stakeout)).isEmpty();
    }

    @Test
    void aStakeoutThatSawNothing_isValid() {
        assertThat(JournalFixtures.violations(observer, "aStakeoutThatSawNothing_isValid",
                stakeout(Duration.ofMinutes(10)))).isEmpty();
    }

    @Test
    void thirtySeconds_isRefused() {
        assertThat(JournalFixtures.violations(observer, "thirtySeconds_isRefused",
                stakeout(Duration.ofSeconds(30)))).containsExactly(".subject.info.durationInRange");
    }

    @Test
    void fourHoursAndAMinute_isRefused() {
        assertThat(JournalFixtures.violations(observer, "fourHoursAndAMinute_isRefused",
                stakeout(Duration.ofHours(4).plusMinutes(1)))).containsExactly(".subject.info.durationInRange");
    }

    @Test
    void theBounds_areAccepted() {
        assertThat(JournalFixtures.violations(observer, "oneMinute", stakeout(Duration.ofMinutes(1)))).isEmpty();
        assertThat(JournalFixtures.violations(observer, "fourHours", stakeout(Duration.ofHours(4)))).isEmpty();
    }

    @Test
    void aSubZoneWithoutAZone_isRefused() {
        Stakeout stakeout = Stakeout.of(info(Duration.ofMinutes(10)).withSubZone(SubZoneName.of("backyard-north")),
                List.of());
        assertThat(JournalFixtures.violations(observer, "aSubZoneWithoutAZone_isRefused", stakeout))
                .containsExactly(".subject.info.subZoneHasZone");
    }

    @Test
    void theTargetAmongTheFinds_isRefused() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(StakeoutFind.of(info.id(), CLOVER, InteractionKind.VISITS, 1)));
        assertThat(JournalFixtures.violations(observer, "theTargetAmongTheFinds_isRefused", stakeout))
                .containsExactly(".subject.targetNotFound");
    }

    @Test
    void findCountZero_isRefused() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(StakeoutFind.of(info.id(), BEE, InteractionKind.VISITS, 0)));
        assertThat(JournalFixtures.violations(observer, "findCountZero_isRefused", stakeout))
                .containsExactly(".subject.finds.found.countPositive");
    }

    @Test
    void aFindOfAnotherStakeout_isRefused() {
        Stakeout stakeout = Stakeout.of(info(Duration.ofMinutes(10)),
                List.of(StakeoutFind.of(StakeoutId.create(), BEE, InteractionKind.VISITS, 1)));
        assertThat(JournalFixtures.violations(observer, "aFindOfAnotherStakeout_isRefused", stakeout))
                .containsExactly(".subject.findsBelongToStakeout");
    }

    @Test
    void twoFindsOfOneSubjectAndKind_areRefused() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(
                StakeoutFind.of(info.id(), BEE, InteractionKind.VISITS, 1),
                StakeoutFind.of(info.id(), BEE, InteractionKind.VISITS, 2)));
        assertThat(JournalFixtures.violations(observer, "twoFindsOfOneSubjectAndKind_areRefused", stakeout))
                .containsExactly(".subject.findsDistinct");
    }

    @Test
    void oneSubjectWithTwoKinds_isAccepted() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(
                StakeoutFind.of(info.id(), BEE, InteractionKind.VISITS, 1),
                StakeoutFind.of(info.id(), BEE, InteractionKind.NECTAR_FROM, 2)));
        assertThat(JournalFixtures.violations(observer, "oneSubjectWithTwoKinds_isAccepted", stakeout)).isEmpty();
    }

    @Test
    void allNull_namesEveryMissingPart() {
        assertThat(JournalFixtures.violations(observer, "allNull_namesEveryMissingPart", new Stakeout(null, null)))
                .containsExactlyInAnyOrder(".subject.info", ".subject.finds");
    }

    @Test
    void aFindWithNothing_namesEveryMissingComponent() {
        assertThat(JournalFixtures.violations(observer, "aFindWithNothing_namesEveryMissingComponent",
                new StakeoutFind(null, null, null)))
                .containsExactlyInAnyOrder(".subject.id", ".subject.stakeoutId", ".subject.found");
    }

    @Test
    void aVisitorWithNothing_namesEveryMissingComponent() {
        assertThat(JournalFixtures.violations(observer, "aVisitorWithNothing_namesEveryMissingComponent",
                new Found.Visitor(null, null, null)))
                .containsExactlyInAnyOrder(".subject.subject", ".subject.kind", ".subject.countPositive");
    }

    @Test
    void aFind_withItsIds_isValid() {
        assertThat(JournalFixtures.violations(observer, "aFind_withItsIds_isValid",
                new StakeoutFind(StakeoutFindId.create(), StakeoutId.create(),
                        new Found.Visitor(BEE, InteractionKind.VISITS, 1))))
                .isEmpty();
    }

    @Test
    void aZoneStakeout_withNoFinds_isValid() {
        assertThat(JournalFixtures.violations(observer, "aZoneStakeout_withNoFinds_isValid",
                zoneStakeout(zoneInfo(ZoneId.create())))).isEmpty();
    }

    @Test
    void aZoneStakeout_withoutAZone_isRefused() {
        assertThat(JournalFixtures.violations(observer, "aZoneStakeout_withoutAZone_isRefused",
                zoneStakeout(zoneInfo(null)))).containsExactly(".subject.info.watchedZoneGiven");
    }

    @Test
    void aZoneStakeout_withAVisitor_isRefused() {
        StakeoutInfo info = zoneInfo(ZoneId.create());
        Stakeout stakeout = zoneStakeout(info, StakeoutFind.of(info.id(), BEE, InteractionKind.VISITS, 1));
        assertThat(JournalFixtures.violations(observer, "aZoneStakeout_withAVisitor_isRefused", stakeout))
                .containsExactly(".subject.findsMatchTarget");
    }

    @Test
    void anOrganismStakeout_withSomethingSpotted_isRefused() {
        StakeoutInfo info = info(Duration.ofMinutes(10));
        Stakeout stakeout = Stakeout.of(info, List.of(StakeoutFind.spotted(info.id(), BEE, null, null, null)));
        assertThat(JournalFixtures.violations(observer, "anOrganismStakeout_withSomethingSpotted_isRefused", stakeout))
                .containsExactly(".subject.findsMatchTarget");
    }

    @Test
    void spotted_inWordsOnly() {
        assertThat(violationsOfSpotted("spotted_inWordsOnly", null, "tiny green beetle", LookedWhere.UNDER_A_LEAF, 1))
                .isEmpty();
    }

    @Test
    void spotted_namedOnly() {
        assertThat(violationsOfSpotted("spotted_namedOnly", BEE, null, LookedWhere.ON_A_PLANT, 2)).isEmpty();
    }

    @Test
    void spotted_namedAndDescribed() {
        assertThat(violationsOfSpotted("spotted_namedAndDescribed", BEE, "carrying pollen", LookedWhere.IN_THE_AIR, 2))
                .isEmpty();
    }

    @Test
    void spotted_withoutACountOrPlace() {
        assertThat(violationsOfSpotted("spotted_withoutACountOrPlace", null, "lots of ants", null, null)).isEmpty();
    }

    @Test
    void spotted_withNeitherNameNorWords_isRefused() {
        assertThat(violationsOfSpotted("spotted_withNeitherNameNorWords_isRefused", null, null, null, 1))
                .containsExactly(".subject.finds.found.namedOrDescribed");
    }

    @Test
    void spotted_withBlankWordsAndNoName_isRefused() {
        assertThat(violationsOfSpotted("spotted_withBlankWordsAndNoName_isRefused", null, "  ", null, 1))
                .containsExactly(".subject.finds.found.namedOrDescribed");
    }

    @Test
    void spotted_withANameAndBlankWords_isRefused() {
        assertThat(violationsOfSpotted("spotted_withANameAndBlankWords_isRefused", BEE, "  ", null, 1))
                .containsExactly(".subject.finds.found.words");
    }

    @Test
    void spotted_wordsOf200Characters_areAccepted() {
        assertThat(violationsOfSpotted("spotted_wordsOf200Characters_areAccepted", null, "a".repeat(200), null, null))
                .isEmpty();
    }

    @Test
    void spotted_wordsOf201Characters_areRefused() {
        assertThat(violationsOfSpotted("spotted_wordsOf201Characters_areRefused", null, "a".repeat(201), null, null))
                .containsExactly(".subject.finds.found.words");
    }

    @Test
    void spotted_countZero_isRefused() {
        assertThat(violationsOfSpotted("spotted_countZero_isRefused", BEE, null, null, 0))
                .containsExactly(".subject.finds.found.countPositive");
    }

    @Test
    void twoSpotted_withTheSameOrganismWordsAndPlace_areRefused() {
        StakeoutInfo info = zoneInfo(ZoneId.create());
        Stakeout stakeout = zoneStakeout(info,
                StakeoutFind.spotted(info.id(), BEE, "on the move", LookedWhere.IN_THE_AIR, 1),
                StakeoutFind.spotted(info.id(), BEE, "on the move", LookedWhere.IN_THE_AIR, 2));
        assertThat(JournalFixtures.violations(observer, "twoSpotted_withTheSameOrganismWordsAndPlace_areRefused",
                stakeout)).containsExactly(".subject.findsDistinct");
    }

    @Test
    void oneOrganismSpottedInTwoPlaces_isAccepted() {
        StakeoutInfo info = zoneInfo(ZoneId.create());
        Stakeout stakeout = zoneStakeout(info,
                StakeoutFind.spotted(info.id(), BEE, null, LookedWhere.IN_THE_AIR, 1),
                StakeoutFind.spotted(info.id(), BEE, null, LookedWhere.ON_A_PLANT, 1));
        assertThat(JournalFixtures.violations(observer, "oneOrganismSpottedInTwoPlaces_isAccepted", stakeout))
                .isEmpty();
    }
}
