package com.naturalist.ecology.journal;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.FileName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.taxonomy.ScientificName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.PendingIdentificationRepository}: the inherited
 * {@link EntityRepositoryTest} cases (ADR-002), the owner-scoped read, the waiting count, the atomic claim and its
 * release, the guarded resubmit and deletes, the worker's and the clean-up's reads, and the delete. The fixtures: Patrick's waiting request, claimed at
 * 2026-04-07T10:01Z; his not-kept and failed ones; Delia's waiting, unclaimed one.
 */
interface EcologyPendingIdentificationRepositoryTest extends EntityRepositoryTest<PendingIdentificationId, PendingIdentification> {

    Instant CLAIMED_AT = Instant.parse("2026-04-07T10:01:00Z");

    @Override
    JournalRepository.PendingIdentificationRepository repository();

    @Override
    default TestEntitySource<PendingIdentificationId, PendingIdentification> source() {
        return db.getNamed(EcologyPendingIdentificationTestEntitySource.class);
    }

    @Override
    default PendingIdentificationId notFoundName() {
        return TestEcologyIdentifiers.NotFound.pending;
    }

    @Override
    default List<PendingIdentificationId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.PendingIdentifications.Waiting.id,
                TestEcologyIdentifiers.PendingIdentifications.NotKept.id);
    }

    @Override
    default PendingIdentification newEntity() {
        return new PendingIdentification(PendingIdentificationId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name, List.of(), List.of(),
                Instant.parse("2026-04-10T09:00:00Z"), null, null, null, null, "the wasp on the fence", null, null,
                null, null, FileName.of("pending-new.jpg"), PendingIdentification.Status.WAITING,
                Instant.parse("2026-04-10T09:05:00Z"), null, null, null);
    }

    @Override
    default PendingIdentification ghostEntity() {
        return new PendingIdentification(PendingIdentificationId.create(),
                TestEcologyIdentifiers.Naturalists.Delia.name, List.of(), List.of(),
                Instant.parse("2026-04-10T09:00:00Z"), null, null, null, null, "the ghost", null, null,
                null, null, FileName.of("pending-ghost.jpg"), PendingIdentification.Status.WAITING,
                Instant.parse("2026-04-10T09:05:00Z"), null, null, null);
    }

    @Override
    default PendingIdentification modifiedEntity(PendingIdentification original) {
        return original.withTarget("a changed target").withNotes("Synthetic test entry: changed.");
    }

    /** The whole entity, answer, failure and claim included, reads back as it was stored. */
    @Test
    default void insert_roundTripsTheAnswerTheFailureAndTheClaim() {
        PendingIdentification notKept = newEntity()
                .asNotKept(new PendingIdentification.Answer("TOO_MANY", ScientificName.of("a b"), "c", "d", null, "e", List.of("x", "y")))
                .withAttemptedAt(CLAIMED_AT);
        PendingIdentification failed = ghostEntity()
                .asFailed(new PendingIdentification.Failure(PendingIdentification.Failure.Reason.BUDGET_EXHAUSTED,
                        "daily", Instant.parse("2026-04-11T00:00:00Z")));

        repository().insert(notKept);
        repository().insert(failed);

        assertThat(repository().getByName(notKept.id())).contains(notKept);
        assertThat(repository().getByName(failed.id())).contains(failed);
    }

    // =========================================================================
    // forNaturalist
    // =========================================================================

    @Test
    default void forNaturalist_nullNaturalist() {
        assertThatThrownBy(() -> repository().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("naturalist");
    }

    @Test
    default void forNaturalist_nullRequest() {
        assertThatThrownBy(() -> repository().forNaturalist(TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    default void forNaturalist_naturalistWithNone_returnsEmptyPage() {
        Page<PendingIdentification> page = repository().forNaturalist(
                TestEcologyIdentifiers.Naturalists.NotFound.name, PageRequest.first(5));

        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void forNaturalist_returnsOnlyThatNaturalistsRequests_newestSubmittedFirst() {
        Page<PendingIdentification> patrick = repository().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.first(10));
        Page<PendingIdentification> delia = repository().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Delia.name, PageRequest.first(10));

        assertThat(patrick.content()).extracting(PendingIdentification::id).containsExactly(
                TestEcologyIdentifiers.PendingIdentifications.Failed.id,
                TestEcologyIdentifiers.PendingIdentifications.NotKept.id,
                TestEcologyIdentifiers.PendingIdentifications.Waiting.id);
        assertThat(delia.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id);
    }

    @Test
    default void forNaturalist_pages() {
        Page<PendingIdentification> first = repository().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 2));
        Page<PendingIdentification> second = repository().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(1, 2));

        assertThat(first.content()).hasSize(2);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.Waiting.id);
        assertThat(second.hasNext()).isFalse();
    }

    // =========================================================================
    // countWaiting
    // =========================================================================

    @Test
    default void countWaiting_nullNaturalist() {
        assertThatThrownBy(() -> repository().countWaiting(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("naturalist");
    }

    @Test
    default void countWaiting_naturalistWithNone_isZero() {
        assertThat(repository().countWaiting(TestEcologyIdentifiers.Naturalists.NotFound.name)).isZero();
    }

    /** Patrick has one waiting request beside a not-kept and a failed one: only the waiting one counts. */
    @Test
    default void countWaiting_countsOnlyThatNaturalistsWaitingRequests() {
        assertThat(repository().countWaiting(TestEcologyIdentifiers.Naturalists.Patrick.name)).isEqualTo(1);

        repository().insert(newEntity());

        assertThat(repository().countWaiting(TestEcologyIdentifiers.Naturalists.Patrick.name)).isEqualTo(2);
        assertThat(repository().countWaiting(TestEcologyIdentifiers.Naturalists.Delia.name)).isEqualTo(1);
    }

    // =========================================================================
    // claim
    // =========================================================================

    @Test
    default void claim_nullArguments() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id;
        Instant now = Instant.parse("2026-04-12T00:00:00Z");

        assertThatThrownBy(() -> repository().claim(null, now, now))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("id");
        assertThatThrownBy(() -> repository().claim(id, null, now))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("now");
        assertThatThrownBy(() -> repository().claim(id, now, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("staleBefore");
    }

    @Test
    default void claim_unknownId_isFalse() {
        Instant now = Instant.parse("2026-04-12T00:00:00Z");

        assertThat(repository().claim(notFoundName(), now, now.minusSeconds(60))).isFalse();
    }

    @Test
    default void claim_anUnclaimedWaitingRequest_isTrue_andRecordsTheClaim() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id;
        Instant now = Instant.parse("2026-04-12T00:00:00Z");

        assertThat(repository().claim(id, now, now.minusSeconds(60))).isTrue();

        assertThat(repository().getByName(id)).get()
                .extracting(PendingIdentification::attemptedAt).isEqualTo(now);
    }

    /** A claim holds until it goes stale: the second claim fails, and one made after the stale bound passes. */
    @Test
    default void claimIsExclusiveUntilStale() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id;
        Instant now = Instant.parse("2026-04-12T00:00:00Z");

        assertThat(repository().claim(id, now, now.minusSeconds(60))).isTrue();
        assertThat(repository().claim(id, now.plusSeconds(10), now.minusSeconds(50))).isFalse();
        assertThat(repository().getByName(id)).get()
                .extracting(PendingIdentification::attemptedAt).isEqualTo(now);

        Instant later = now.plusSeconds(600);
        assertThat(repository().claim(id, later, now.plusSeconds(1))).isTrue();
        assertThat(repository().getByName(id)).get()
                .extracting(PendingIdentification::attemptedAt).isEqualTo(later);
    }

    /** A claim made exactly at the stale bound is not stale: the bound is strictly before. */
    @Test
    default void claim_aClaimMadeAtTheStaleBound_isNotStale() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.Waiting.id;

        assertThat(repository().claim(id, CLAIMED_AT.plusSeconds(100), CLAIMED_AT)).isFalse();
        assertThat(repository().claim(id, CLAIMED_AT.plusSeconds(100), CLAIMED_AT.plusSeconds(1))).isTrue();
    }

    @Test
    default void claimRefusesASettledRow() {
        Instant now = Instant.parse("2026-04-12T00:00:00Z");
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;
        PendingIdentificationId failed = TestEcologyIdentifiers.PendingIdentifications.Failed.id;
        PendingIdentification before = repository().getByName(notKept).orElseThrow();

        assertThat(repository().claim(notKept, now, now.plusSeconds(1))).isFalse();
        assertThat(repository().claim(failed, now, now.plusSeconds(1))).isFalse();
        assertThat(repository().getByName(notKept)).contains(before);
    }

    // =========================================================================
    // releaseClaim
    // =========================================================================

    @Test
    default void releaseClaim_nullId() {
        assertThatThrownBy(() -> repository().releaseClaim(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void releaseClaim_unknownId_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().releaseClaim(notFoundName())).doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void releaseClaim_makesTheRequestClaimableAgain() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.Waiting.id;
        Instant now = CLAIMED_AT.plusSeconds(5);
        assertThat(repository().claim(id, now, CLAIMED_AT.minusSeconds(60))).isFalse();

        repository().releaseClaim(id);

        assertThat(repository().getByName(id)).get().extracting(PendingIdentification::attemptedAt).isNull();
        assertThat(repository().claim(id, now, CLAIMED_AT.minusSeconds(60))).isTrue();
    }

    @Test
    default void releaseClaim_aSettledRow_isLeftAsItWas() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;
        PendingIdentification before = repository().getByName(id).orElseThrow();

        repository().releaseClaim(id);

        assertThat(repository().getByName(id)).contains(before);
    }

    // =========================================================================
    // settle
    // =========================================================================

    @Test
    default void settle_nullRequest() {
        assertThatThrownBy(() -> repository().settle(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("settled");
    }

    @Test
    default void settle_unknownRequest_isFalse_andWritesNothing() {
        long before = source().entityStream().count();
        PendingIdentification ghost = ghostEntity().asFailed(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.TIMED_OUT, null, null));

        assertThat(repository().settle(ghost)).isFalse();

        assertThat(repository().getByName(ghost.id())).isEmpty();
        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void settle_aSettledRequest_isFalse_andLeavesItAsItWas() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;
        PendingIdentification before = repository().getByName(id).orElseThrow();

        assertThat(repository().settle(before.asFailed(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.VENDOR_ERROR, null, null)))).isFalse();

        assertThat(repository().getByName(id)).contains(before);
    }

    @Test
    default void settle_aWaitingRequest_isTrue_andWritesTheAnswer() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.Waiting.id;
        PendingIdentification settled = repository().getByName(id).orElseThrow()
                .asNotKept(new PendingIdentification.Answer("NOT_FOUND", null, null, "Only a leaf.", null, null,
                        null));

        assertThat(repository().settle(settled)).isTrue();

        assertThat(repository().getByName(id)).contains(settled);
    }

    // =========================================================================
    // deleteWaiting
    // =========================================================================

    @Test
    default void deleteWaiting_nullId() {
        assertThatThrownBy(() -> repository().deleteWaiting(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void deleteWaiting_unknownId_isFalse() {
        long before = source().entityStream().count();

        assertThat(repository().deleteWaiting(notFoundName())).isFalse();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void deleteWaiting_aSettledRequest_isFalse_andKeepsIt() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.Failed.id;
        PendingIdentification before = repository().getByName(id).orElseThrow();

        assertThat(repository().deleteWaiting(id)).isFalse();

        assertThat(repository().getByName(id)).contains(before);
    }

    @Test
    default void deleteWaiting_aWaitingRequest_isTrue_andRemovesIt() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id;

        assertThat(repository().deleteWaiting(id)).isTrue();

        assertThat(repository().getByName(id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.PendingIdentifications.Waiting.id)).isPresent();
    }

    // =========================================================================
    // resubmit
    // =========================================================================

    @Test
    default void resubmit_nullRequest() {
        assertThatThrownBy(() -> repository().resubmit(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    default void resubmit_unknownRequest_isFalse_andWritesNothing() {
        long before = source().entityStream().count();

        assertThat(repository().resubmit(ghostEntity())).isFalse();

        assertThat(repository().getByName(ghostEntity().id())).isEmpty();
        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void resubmit_aSettledRequest_isTrue_andWritesItWaiting() {
        PendingIdentification failed = repository().getByName(TestEcologyIdentifiers.PendingIdentifications.Failed.id)
                .orElseThrow();
        PendingIdentification again = failed.withStatus(PendingIdentification.Status.WAITING).withFailure(null)
                .withTarget("the wasp again");

        assertThat(repository().resubmit(again)).isTrue();

        assertThat(repository().getByName(again.id())).contains(again);
    }

    /** Two retries of one settled request: the first writes it waiting, the second finds it waiting and writes nothing. */
    @Test
    default void resubmit_aWaitingRequest_isFalse_andLeavesItAsItWas() {
        PendingIdentification waiting = repository().getByName(TestEcologyIdentifiers.PendingIdentifications.Waiting.id)
                .orElseThrow();

        assertThat(repository().resubmit(waiting.withTarget("a second retry"))).isFalse();

        assertThat(repository().getByName(waiting.id())).contains(waiting);
    }

    // =========================================================================
    // deleteSettled
    // =========================================================================

    @Test
    default void deleteSettled_nullId() {
        assertThatThrownBy(() -> repository().deleteSettled(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void deleteSettled_unknownId_isFalse() {
        long before = source().entityStream().count();

        assertThat(repository().deleteSettled(notFoundName())).isFalse();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void deleteSettled_aWaitingRequest_isFalse_andKeepsIt() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.Waiting.id;
        PendingIdentification before = repository().getByName(id).orElseThrow();

        assertThat(repository().deleteSettled(id)).isFalse();

        assertThat(repository().getByName(id)).contains(before);
    }

    @Test
    default void deleteSettled_aSettledRequest_isTrue_andRemovesIt() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        assertThat(repository().deleteSettled(id)).isTrue();

        assertThat(repository().getByName(id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.PendingIdentifications.Failed.id)).isPresent();
    }

    // =========================================================================
    // claimable
    // =========================================================================

    @Test
    default void claimable_nullArguments() {
        Instant bound = Instant.parse("2026-04-12T00:00:00Z");

        assertThatThrownBy(() -> repository().claimable(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("staleBefore");
        assertThatThrownBy(() -> repository().claimable(bound, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("request");
    }

    @Test
    default void claimable_noneStale_returnsOnlyTheUnclaimedWaitingRequest() {
        Page<PendingIdentification> page = repository().claimable(
                CLAIMED_AT.minusSeconds(60), PageRequest.first(10));

        assertThat(page.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id);
    }

    /** Oldest submitted first: Patrick's request (10:00) before Delia's (11:00), once Patrick's claim is stale. */
    @Test
    default void claimable_staleClaimsCount_oldestSubmittedFirst_andSettledNever() {
        Page<PendingIdentification> page = repository().claimable(
                CLAIMED_AT.plusSeconds(1), PageRequest.first(10));

        assertThat(page.content()).extracting(PendingIdentification::id).containsExactly(
                TestEcologyIdentifiers.PendingIdentifications.Waiting.id,
                TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id);
    }

    @Test
    default void claimable_pages() {
        Page<PendingIdentification> first = repository().claimable(CLAIMED_AT.plusSeconds(1), PageRequest.of(0, 1));
        Page<PendingIdentification> second = repository().claimable(CLAIMED_AT.plusSeconds(1), PageRequest.of(1, 1));

        assertThat(first.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.Waiting.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id);
        assertThat(second.hasNext()).isFalse();
    }

    // =========================================================================
    // settledBefore
    // =========================================================================

    @Test
    default void settledBefore_nullArguments() {
        Instant bound = Instant.parse("2026-04-12T00:00:00Z");

        assertThatThrownBy(() -> repository().settledBefore(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("before");
        assertThatThrownBy(() -> repository().settledBefore(bound, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContainingAll("request");
    }

    @Test
    default void settledBefore_nothingSettledThatEarly_returnsEmpty() {
        assertThat(repository().settledBefore(Instant.parse("2026-04-08T09:00:00Z"), PageRequest.first(10)).isEmpty())
                .isTrue();
    }

    /** Strictly before, settled only, oldest first: the waiting requests never appear. */
    @Test
    default void settledBefore_returnsTheSettledRequestsSubmittedStrictlyBefore_oldestFirst() {
        Page<PendingIdentification> some = repository().settledBefore(
                Instant.parse("2026-04-09T08:00:00Z"), PageRequest.first(10));
        Page<PendingIdentification> all = repository().settledBefore(
                Instant.parse("2026-04-12T00:00:00Z"), PageRequest.first(10));

        assertThat(some.content()).extracting(PendingIdentification::id)
                .containsExactly(TestEcologyIdentifiers.PendingIdentifications.NotKept.id);
        assertThat(all.content()).extracting(PendingIdentification::id).containsExactly(
                TestEcologyIdentifiers.PendingIdentifications.NotKept.id,
                TestEcologyIdentifiers.PendingIdentifications.Failed.id);
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    default void delete_nullId() {
        assertThatThrownBy(() -> repository().delete(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void delete_unknownId_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().delete(notFoundName())).doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void delete_removesTheRequest() {
        PendingIdentificationId id = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        repository().delete(id);

        assertThat(repository().getByName(id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.PendingIdentifications.Waiting.id)).isPresent();
    }
}
