package com.naturalist.ecology.journal;

import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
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
                .containsExactly(".subject.finds.countPositive");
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
                new StakeoutFind(null, null, null, null, null)))
                .containsExactlyInAnyOrder(".subject.id", ".subject.stakeoutId", ".subject.subject", ".subject.kind",
                        ".subject.countPositive");
    }

    @Test
    void aFind_withItsIds_isValid() {
        assertThat(JournalFixtures.violations(observer, "aFind_withItsIds_isValid",
                new StakeoutFind(StakeoutFindId.create(), StakeoutId.create(), BEE, InteractionKind.VISITS, 1)))
                .isEmpty();
    }
}
