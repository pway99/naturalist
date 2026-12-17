package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.naturalist.NaturalistName;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * In-memory {@link JournalRepository.PendingIdentificationRepository} backed by
 * {@link EcologyPendingIdentificationTestEntitySource}. A claim, a settle, a resubmit and a guarded delete are each made
 * under the repository's lock, standing in for the rdbms adapter's single guarded {@code UPDATE} or {@code DELETE}.
 */
@MockDomainService
class EcologyPendingIdentificationRepositoryMock
        extends AbstractTestEntityRepository<PendingIdentificationId, PendingIdentification,
        EcologyPendingIdentificationTestEntitySource>
        implements JournalRepository.PendingIdentificationRepository {

    private static final Comparator<PendingIdentification> NEWEST_FIRST =
            Comparator.comparing(PendingIdentification::submittedAt, Comparator.reverseOrder())
                    .thenComparing(pending -> NamedValues.value(pending.id()).toString());

    private static final Comparator<PendingIdentification> OLDEST_FIRST =
            Comparator.comparing(PendingIdentification::submittedAt)
                    .thenComparing(pending -> NamedValues.value(pending.id()).toString());

    EcologyPendingIdentificationRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public Page<PendingIdentification> forNaturalist(NaturalistName naturalist, PageRequest request) {
        observer().arguments("forNaturalist", i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<PendingIdentification> newestFirst = testEntitySource().entityStream()
                .filter(pending -> naturalist.equals(pending.naturalist()))
                .sorted(NEWEST_FIRST)
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public Integer countWaiting(NaturalistName naturalist) {
        observer().arguments("countWaiting", i -> i
                .identifier(naturalist, "naturalist"))
                .throwWhenInvalid();
        return Math.toIntExact(testEntitySource().entityStream()
                .filter(pending -> naturalist.equals(pending.naturalist()))
                .filter(PendingIdentification::waiting)
                .count());
    }

    @Override
    public synchronized boolean claim(PendingIdentificationId id, Instant now, Instant staleBefore) {
        observer().arguments("claim", i -> i
                .entityId(id, "id")
                .notNull(now, "now")
                .notNull(staleBefore, "staleBefore"))
                .throwWhenInvalid();
        Optional<PendingIdentification> found = testEntitySource().entityStream()
                .filter(pending -> id.equals(pending.id()))
                .findFirst();
        if (found.isEmpty() || !found.get().isClaimableAt(staleBefore)) {
            return false;
        }
        testEntitySource().update(found.get().withAttemptedAt(now));
        return true;
    }

    @Override
    public synchronized void releaseClaim(PendingIdentificationId id) {
        observer().arguments("releaseClaim", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().entityStream()
                .filter(pending -> id.equals(pending.id()))
                .filter(PendingIdentification::waiting)
                .findFirst()
                .ifPresent(pending -> testEntitySource().update(pending.withAttemptedAt(null)));
    }

    @Override
    public synchronized boolean settle(PendingIdentification settled) {
        observer().arguments("settle", i -> i
                .namedEntity(settled, "settled"))
                .throwWhenInvalid();
        boolean waiting = testEntitySource().entityStream()
                .anyMatch(pending -> settled.id().equals(pending.id()) && pending.waiting());
        if (!waiting) {
            return false;
        }
        testEntitySource().update(settled);
        return true;
    }

    @Override
    public synchronized boolean deleteWaiting(PendingIdentificationId id) {
        observer().arguments("deleteWaiting", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        boolean waiting = testEntitySource().entityStream()
                .anyMatch(pending -> id.equals(pending.id()) && pending.waiting());
        if (!waiting) {
            return false;
        }
        testEntitySource().delete(Set.of(id));
        return true;
    }

    @Override
    public synchronized boolean resubmit(PendingIdentification request) {
        observer().arguments("resubmit", i -> i
                .namedEntity(request, "request"))
                .throwWhenInvalid();
        boolean settled = testEntitySource().entityStream()
                .anyMatch(pending -> request.id().equals(pending.id()) && !pending.waiting());
        if (!settled) {
            return false;
        }
        testEntitySource().update(request);
        return true;
    }

    @Override
    public synchronized boolean deleteSettled(PendingIdentificationId id) {
        observer().arguments("deleteSettled", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        boolean settled = testEntitySource().entityStream()
                .anyMatch(pending -> id.equals(pending.id()) && !pending.waiting());
        if (!settled) {
            return false;
        }
        testEntitySource().delete(Set.of(id));
        return true;
    }

    @Override
    public Page<PendingIdentification> claimable(Instant staleBefore, PageRequest request) {
        observer().arguments("claimable", i -> i
                .notNull(staleBefore, "staleBefore")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<PendingIdentification> oldestFirst = testEntitySource().entityStream()
                .filter(pending -> pending.isClaimableAt(staleBefore))
                .sorted(OLDEST_FIRST)
                .toList();
        return EcologyPaging.page(oldestFirst, request);
    }

    @Override
    public Page<PendingIdentification> settledBefore(Instant before, PageRequest request) {
        observer().arguments("settledBefore", i -> i
                .notNull(before, "before")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<PendingIdentification> oldestFirst = testEntitySource().entityStream()
                .filter(pending -> !pending.waiting())
                .filter(pending -> pending.submittedAt().isBefore(before))
                .sorted(OLDEST_FIRST)
                .toList();
        return EcologyPaging.page(oldestFirst, request);
    }

    @Override
    public void delete(PendingIdentificationId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }
}
