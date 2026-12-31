package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PendingIdentificationTest {

    private static final Observer observer = Observer.forClass(PendingIdentificationTest.class);

    private static final Instant SUBMITTED = Instant.parse("2026-07-01T12:00:00Z");

    private static PendingIdentification waiting() {
        return new PendingIdentification(PendingIdentificationId.create(), NaturalistName.of("pat"),
                List.of(new Participant(CLOVER, null, null)), List.of(), SUBMITTED, null, null, null, null,
                "the bee on it", 2, "adult", "by the gate", null, FileName.of("bee.jpg"),
                PendingIdentification.Status.WAITING, SUBMITTED, null, null, null);
    }

    private static PendingIdentification.Answer answer(String reason) {
        return new PendingIdentification.Answer(reason, ScientificName.of("apis mellifera"), "honey bee", null, null, "striped abdomen",
                List.of("Animalia", "Arthropoda"));
    }

    private static List<String> violations(String method, PendingIdentification pending) {
        return JournalFixtures.violations(observer, method, pending);
    }

    @Test
    void waiting_hasNoViolations() {
        assertThat(violations("waiting_hasNoViolations", waiting())).isEmpty();
    }

    @Test
    void waitingAndClaimed_hasNoViolations() {
        assertThat(violations("waitingAndClaimed_hasNoViolations", waiting().withAttemptedAt(SUBMITTED.plusSeconds(5))))
                .isEmpty();
    }

    @Test
    void notKept_withItsAnswer_hasNoViolations() {
        PendingIdentification notKept = waiting().asNotKept(answer("NOT_FOUND"));
        assertThat(violations("notKept_withItsAnswer_hasNoViolations", notKept)).isEmpty();
    }

    @Test
    void failed_withItsFailure_hasNoViolations() {
        PendingIdentification failed = waiting().asFailed(
                new PendingIdentification.Failure(PendingIdentification.Failure.Reason.BUDGET_EXHAUSTED, "daily",
                        SUBMITTED.plusSeconds(3600)));
        assertThat(violations("failed_withItsFailure_hasNoViolations", failed)).isEmpty();
    }

    @Test
    void waiting_withAnAnswer_isRefused() {
        PendingIdentification bad = new PendingIdentification(waiting().id(), waiting().naturalist(),
                waiting().searched(), List.of(), SUBMITTED, null, null, null, null, "t", null, null, null, null,
                FileName.of("bee.jpg"), PendingIdentification.Status.WAITING, SUBMITTED, null, answer("NOT_FOUND"), null);
        assertThat(violations("waiting_withAnAnswer_isRefused", bad)).containsExactly(".subject.answerIffNotKept");
    }

    @Test
    void notKept_withoutAnAnswer_isRefused() {
        PendingIdentification bad = waiting().asNotKept(answer("NOT_FOUND")).withAnswer(null);
        assertThat(violations("notKept_withoutAnAnswer_isRefused", bad)).contains(".subject.answerIffNotKept");
    }

    @Test
    void failed_withoutAFailure_isRefused() {
        PendingIdentification bad = waiting().withStatus(PendingIdentification.Status.FAILED);
        assertThat(violations("failed_withoutAFailure_isRefused", bad)).containsExactly(".subject.failureIffFailed");
    }

    @Test
    void waiting_withAFailure_isRefused() {
        PendingIdentification bad = waiting().withFailure(
                new PendingIdentification.Failure(PendingIdentification.Failure.Reason.TIMED_OUT, null, null));
        assertThat(violations("waiting_withAFailure_isRefused", bad)).containsExactly(".subject.failureIffFailed");
    }

    @Test
    void noPhoto_isRefusedUnlessTheAddressWasRevealed() {
        assertThat(violations("noPhoto_isRefusedUnlessTheAddressWasRevealed", waiting().withPhoto(null)))
                .containsExactly(".subject.photoPresent");
        assertThat(violations("noPhoto_isRefusedUnlessTheAddressWasRevealed", waiting().asNotKept(answer("NOT_FOUND")).withPhoto(null)))
                .containsExactly(".subject.photoPresent");
    }

    @Test
    void noPhoto_withTheAddressRevealed_isAccepted() {
        PendingIdentification revealed = waiting().asNotKept(answer("REVEALS_ADDRESS")).withPhoto(null);
        assertThat(violations("noPhoto_withTheAddressRevealed_isAccepted", revealed)).isEmpty();
    }

    @Test
    void blankTarget_isRefused() {
        assertThat(violations("blankTarget_isRefused", waiting().withTarget(" ")))
                .containsExactly(".subject.target");
    }

    @Test
    void isClaimableAt_nullBound_isRefused() {
        assertThatThrownBy(() -> waiting().isClaimableAt(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("staleBefore");
    }

    @Test
    void overlongTarget_isRefused() {
        assertThat(violations("overlongTarget_isRefused", waiting().withTarget("x".repeat(IdentifyRow.MAX_TARGET_LENGTH))))
                .isEmpty();
        assertThat(violations("overlongTarget_isRefused",
                waiting().withTarget("x".repeat(IdentifyRow.MAX_TARGET_LENGTH + 1))))
                .containsExactly(".subject.target");
    }

    @Test
    void subZoneWithoutZone_isRefused() {
        assertThat(violations("subZoneWithoutZone_isRefused", waiting().withSubZone(SubZoneName.of("north-end"))))
                .containsExactly(".subject.subZoneHasZone");
        assertThat(violations("subZoneWithoutZone_isRefused", waiting().withZone(ZoneId.create()).withSubZone(SubZoneName.of("north-end"))))
                .isEmpty();
    }

    @Test
    void sameSearchedSubjectTwice_isRefused() {
        PendingIdentification twice = waiting().withSearched(
                List.of(new Participant(BEE, 1, null), new Participant(BEE, 2, null)));
        assertThat(violations("sameSearchedSubjectTwice_isRefused", twice)).containsExactly(".subject.searchedDistinct");
    }

    @Test
    void nonPositiveCount_isRefused() {
        assertThat(violations("nonPositiveCount_isRefused", waiting().withCount(0))).containsExactly(".subject.countPositive");
    }

    @Test
    void overlongNotes_isRefused() {
        assertThat(violations("overlongNotes_isRefused", waiting().withNotes("x".repeat(Sighting.MAX_NOTES_LENGTH + 1))))
                .containsExactly(".subject.notes");
    }

    @Test
    void aLimitOrResetTime_onAnyOtherFailure_isRefused() {
        PendingIdentification.Failure timedOut = new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.TIMED_OUT, "daily", SUBMITTED);
        assertThat(violations("aLimitOrResetTime_onAnyOtherFailure_isRefused", waiting().asFailed(timedOut)))
                .containsExactly(".subject.failure.limitOnlyForBudgetExhausted");
    }
}
