package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ImageMetadata;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.UnreadablePhotoException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.StoredImage;
import com.naturalist.taxonomy.ScientificName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Settles submitted identification requests in the background. On {@link IdentificationSubmitted} it starts a virtual
 * thread for the request, which waits for one of {@link #CONCURRENT} permits (as many as the
 * {@code vision.identification} bulkhead admits, so requests queue here instead of meeting a full bulkhead), claims the
 * request, reads its stored photo back and asks the model once through {@link IdentificationCommand#identify}. Then:
 *
 * <ul>
 *   <li>a kept answer becomes the sighting ({@link EcologySightingCommandImpl#recordKept}), and the request and its
 *       photo go; one that can no longer be recorded, or whose write fails, fails the request
 *       {@code NOT_RECORDABLE};</li>
 *   <li>an answer not kept, or refused {@code UNPLACEABLE}, settles the request {@code NOT_KEPT} with the model's words;
 *       a photo that revealed an address is deleted at once;</li>
 *   <li>a refusal for the budget, a timeout, an unusable photo or any other failure fails the request with its reason;
 *       a refusal for the rate or a busy bulkhead (refused before anything was charged) gives the claim back and the
 *       request waits for the next sweep.</li>
 * </ul>
 *
 * Every failure is noticed as swallowed: the request carries it to the naturalist, and nothing is retried on its own.
 * Once the model has answered, the identification is charged: any later failure settles the request {@code FAILED}
 * rather than leave it claimed for a sweep to identify, and charge, again.
 * Every write after the model call is conditional on the request still waiting ({@code settle}, {@code deleteWaiting}),
 * so a request discarded while the model worked is left gone, counted at INFO, and nothing is written for it.
 */
@DomainService
class EcologyIdentificationWorker implements AutoCloseable {

    /** How many requests are worked at once: the {@code vision.identification} bulkhead's size. */
    static final int CONCURRENT = 2;
    /** How long {@link #close()} waits for interrupted threads to finish their writes. */
    private static final Duration CLOSE_WAIT = Duration.ofSeconds(5);

    private static final Observer observer = Observer.forClass(EcologyIdentificationWorker.class);
    private final JournalRepository.PendingIdentificationRepository requests;
    private final EcologyPendingIdentifications pendingIdentifications;
    private final EcologySightingCommandImpl sightingCommand;
    private final IdentificationCommand identificationCommand;
    private final ImageStore imageStore;
    private final Semaphore permits = new Semaphore(CONCURRENT, true);
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    EcologyIdentificationWorker(DomainEvents events, JournalRepository.PendingIdentificationRepository requests,
                                EcologyPendingIdentifications pendingIdentifications,
                                EcologySightingCommandImpl sightingCommand,
                                IdentificationCommand identificationCommand, ImageStore imageStore) {
        this.requests = requests;
        this.pendingIdentifications = pendingIdentifications;
        this.sightingCommand = sightingCommand;
        this.identificationCommand = identificationCommand;
        this.imageStore = imageStore;
        events.subscribe(IdentificationSubmitted.class, this::dispatch);
    }

    /**
     * Hands the request to a thread of its own, so the event lane only dispatches. After {@link #close()} the hand-over
     * is rejected and noticed by the event subscription; the request stays waiting for the next sweep.
     */
    private void dispatch(IdentificationSubmitted event) {
        threads.execute(() -> workWithPermit(event.id()));
    }

    private void workWithPermit(PendingIdentificationId id) {
        MethodObserver methodObserver = observer.forMethod("workWithPermit");
        try {
            permits.acquire();
        } catch (InterruptedException e) {
            // shut down while queued: the request is unclaimed and waits for the next sweep
            methodObserver.noticeError("permitAcquire", e, Handling.SWALLOWED);
            Thread.currentThread().interrupt();
            return;
        }
        try {
            if (threads.isShutdown()) {
                // close() interrupts one thread at a time: a running request gave this permit back before this
                // thread's own interrupt came, and a stopping app starts no model call
                methodObserver.refused("workerOpen").observe(Level.INFO);
                return;
            }
            work(id);
        } catch (RuntimeException e) {
            // the request's own reads and writes failed: it stays waiting, and a sweep resumes it once its claim is stale
            methodObserver.noticeError("requestWork", e, Handling.SWALLOWED);
        } finally {
            permits.release();
        }
    }

    /** Claims and settles one request, on the calling thread. */
    void work(PendingIdentificationId id) {
        MethodObserver methodObserver = observer.forMethod("work");
        methodObserver.arguments(i -> i.entityId(id, "id")).throwWhenInvalid();
        Instant now = pendingIdentifications.now();
        if (!requests.claim(id, now, now.minus(JournalCommand.PendingIdentificationCommand.STALE_CLAIM))) {
            // settled, discarded, or claimed by a worker that is still within its bound: nothing to do here
            methodObserver.refused("requestClaimable").observe(Level.INFO);
            return;
        }
        Optional<PendingIdentification> claimed = requests.getByName(id);
        if (claimed.isEmpty()) {
            // discarded between the claim and this read
            methodObserver.refused("requestStillPresent").observe(Level.INFO);
            return;
        }
        PendingIdentification request = claimed.get();
        methodObserver.state(s -> s.namedEntity(request, "request")).throwWhenInvalid();
        Optional<ImageUpload> photo = readPhoto(methodObserver, request);
        if (photo.isEmpty()) {
            settle(methodObserver, request.asFailed(failure(PendingIdentification.Failure.Reason.PHOTO_UNUSABLE)));
            return;
        }
        IdentificationOutcome outcome;
        try {
            ImageMetadata metadata = new ImageMetadata(request.location(), request.observedOn());
            methodObserver.state(s -> s
                    .valueObject(metadata, "metadata"))
                    .throwWhenInvalid();
            outcome = identificationCommand.identify(photo.get(), metadata, request.naturalist(),
                    request.target(), null, request.area());
        } catch (IdentificationRefused refused) {
            // a refusal of the pipeline's own, settled by its reason; each is a decision, counted at INFO, but a
            // correction's, which identify never raises: a fault, noticed, and the request fails
            switch (refused.reason()) {
                case RATE_LIMITED, BUSY -> {
                    // refused before the reservation, so nothing was charged: a deferral, and the next sweep tries
                    // again
                    methodObserver.refused("identificationAdmitted").observe(Level.INFO);
                    requests.releaseClaim(id);
                }
                case UNPLACEABLE -> {
                    // the model answered, so this is charged: the writes are not refused for an interrupt that came
                    // meanwhile (the thread ends with this request, so the flag is not restored), and a failed settle
                    // is counted rather than leave the request claimed for the sweep to identify, and charge, again
                    Thread.interrupted();
                    methodObserver.refused("identificationKept").observe(Level.INFO);
                    settleCharged(methodObserver, request.asNotKept(new PendingIdentification.Answer(
                            IdentificationRefused.Reason.UNPLACEABLE.name(), null, null, null, null, null, null)));
                }
                case BUDGET_EXHAUSTED -> {
                    methodObserver.refused("withinBudget").observe(Level.INFO);
                    settle(methodObserver, request.asFailed(new PendingIdentification.Failure(
                            PendingIdentification.Failure.Reason.BUDGET_EXHAUSTED,
                            StringUtils.defaultIfBlank(refused.detail(), null), refused.resetAt())));
                }
                case UNKNOWN_PAGE, RANK_NOT_IDENTIFIABLE, NO_RECEIVER, NEEDS_VISION -> {
                    methodObserver.noticeError("identify", refused, Handling.SWALLOWED);
                    settle(methodObserver, request.asFailed(
                            failure(PendingIdentification.Failure.Reason.VENDOR_ERROR)));
                }
            }
            return;
        } catch (RuntimeException e) {
            methodObserver.noticeError("identify", e, Handling.SWALLOWED);
            if (threads.isShutdown()) {
                // the app is stopping and interrupted the call: the request is not the naturalist's to retry, so it
                // waits for the sweep after the restart. The flag is cleared first, so the write is not refused on
                // an interrupted thread; the thread ends with this request, so nothing restores it
                Thread.interrupted();
                requests.releaseClaim(id);
                return;
            }
            settle(methodObserver, request.asFailed(failure(reasonFor(e))));
            return;
        }
        // the identification is charged from here: an interrupt that came while the model answered must not refuse
        // the writes that record it, and the thread ends with this request, so the flag is cleared and not restored
        Thread.interrupted();
        try {
            answer(methodObserver, request, outcome, photo.get());
        } catch (RuntimeException e) {
            // a request left claimed would be identified, and charged, again by the sweep: it fails instead
            methodObserver.noticeError("answerRecord", e, Handling.SWALLOWED);
            settleCharged(methodObserver,
                    request.asFailed(failure(PendingIdentification.Failure.Reason.VENDOR_ERROR)));
        }
    }

    /** Turns the model's answer into the request's outcome: a sighting, a not-kept answer or the vendor's failure. */
    private void answer(MethodObserver methodObserver, PendingIdentification request, IdentificationOutcome outcome,
                        ImageUpload photo) {
        if (methodObserver.state(s -> s.valueObject(outcome, "outcome")).observe(Level.WARN).isNotValid()) {
            // the pipeline answered something it should not: the naturalist sees it as the vendor's failure
            settle(methodObserver, request.asFailed(failure(PendingIdentification.Failure.Reason.VENDOR_ERROR)));
            return;
        }
        switch (outcome) {
            case IdentificationOutcome.Received received -> recordKept(methodObserver, request, received, photo);
            case IdentificationOutcome.NotKept notKept -> {
                methodObserver.refused("identificationKept").observe(Level.INFO);
                settleNotKept(methodObserver, request, answerOf(methodObserver, notKept));
            }
        }
    }

    /**
     * Records the kept answer's sighting, which deletes the request in the same transaction, then deletes the waiting
     * photo; the sighting keeps its own copy. A request that can no longer be recorded, or whose write fails, fails
     * {@code NOT_RECORDABLE} and keeps its photo for a retry; one discarded while the model worked is left gone, with
     * nothing written.
     */
    private void recordKept(MethodObserver methodObserver, PendingIdentification request,
                            IdentificationOutcome.Received received, ImageUpload photo) {
        try {
            sightingCommand.recordKept(request, received, photo);
        } catch (PendingIdentificationGoneException gone) {
            // nothing was written, and the discard took the photo
            methodObserver.refused("requestStillPresent").observe(Level.INFO);
            return;
        } catch (RuntimeException notRecordable) {
            // a check the answer no longer passes, or the write failing: charged, so the request fails, never waits
            methodObserver.noticeError("sightingRecord", notRecordable, Handling.SWALLOWED);
            settleCharged(methodObserver,
                    request.asFailed(failure(PendingIdentification.Failure.Reason.NOT_RECORDABLE)));
            return;
        }
        if (request.photo() != null) {
            pendingIdentifications.deletePhoto(request.photo());
        }
    }

    /** Settles the request not kept; a photo that revealed an address is deleted at once and never kept for a retry. */
    private void settleNotKept(MethodObserver methodObserver, PendingIdentification request,
                               PendingIdentification.Answer answer) {
        if (!PendingIdentification.REVEALS_ADDRESS.equals(answer.reason())) {
            settle(methodObserver, request.asNotKept(answer));
            return;
        }
        // the row stops referring to the photo before the photo goes; a discarded request took its photo with it
        if (settle(methodObserver, request.asNotKept(answer).withPhoto(null)) && request.photo() != null) {
            pendingIdentifications.deletePhoto(request.photo());
        }
    }

    /**
     * Writes the settled request over the waiting one. A request no longer waiting (its naturalist discarded it while
     * the model worked) is counted at INFO and left as it is; answers whether it was written. A settled request that
     * is not valid is written as the vendor's failure instead; when that is not valid either, nothing is written and
     * the claim is given back for the sweep.
     */
    private boolean settle(MethodObserver methodObserver, PendingIdentification settled) {
        PendingIdentification written = settled;
        if (methodObserver.state(s -> s.namedEntity(settled, "settled")).observe(Level.WARN).isNotValid()) {
            PendingIdentification settledAsFailed =
                    settled.asFailed(failure(PendingIdentification.Failure.Reason.VENDOR_ERROR));
            if (methodObserver.state(s -> s.namedEntity(settledAsFailed, "settledAsFailed")).observe(Level.WARN)
                    .isNotValid()) {
                requests.releaseClaim(settled.id());
                return false;
            }
            written = settledAsFailed;
        }
        boolean stored = requests.settle(written);
        if (!stored) {
            methodObserver.refused("requestStillPresent").observe(Level.INFO);
        }
        return stored;
    }

    /**
     * Settles a request whose identification was charged. A settle that fails (the database is down) is counted and
     * left: the request stays claimed, and the sweep takes it again once the claim is stale.
     */
    private void settleCharged(MethodObserver methodObserver, PendingIdentification settled) {
        try {
            settle(methodObserver, settled);
        } catch (RuntimeException e) {
            methodObserver.noticeError("requestSettle", e, Handling.SWALLOWED);
        }
    }

    /** The stored photo as an upload, or empty (counted) when it is gone or cannot be read. */
    private Optional<ImageUpload> readPhoto(MethodObserver methodObserver, PendingIdentification request) {
        FileName photo = request.photo();
        if (methodObserver.state(s -> s.notNull(photo, "photo")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Optional<StoredImage> stored;
        try {
            stored = imageStore.read(EcologyPendingIdentifications.PHOTO_SPACE, photo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoStoreRead", e, Handling.SWALLOWED);
            return Optional.empty();
        }
        if (stored.isEmpty()) {
            methodObserver.refused("photoPresent").observe(Level.WARN);
            return Optional.empty();
        }
        try {
            ImageUpload upload = ImageUpload.of(stored.get().readAllBytes());
            return methodObserver.state(s -> s
                    .valueObject(upload, "upload"))
                    .observe(Level.WARN)
                    .whenValid(() -> Optional.of(upload))
                    .otherwise(Optional::empty);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoBytesRead", e, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    private static PendingIdentification.Failure failure(PendingIdentification.Failure.Reason reason) {
        return new PendingIdentification.Failure(reason, null, null);
    }

    /**
     * Why a failed identification failed: a timeout anywhere in its causes (the resilience adapter wraps the
     * {@link TimeoutException}), a photo the store or the identification refused, else the vendor's failure.
     */
    private static PendingIdentification.Failure.Reason reasonFor(RuntimeException e) {
        if (e instanceof ImageRefusedException || e instanceof UnreadablePhotoException) {
            return PendingIdentification.Failure.Reason.PHOTO_UNUSABLE;
        }
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException) {
                return PendingIdentification.Failure.Reason.TIMED_OUT;
            }
        }
        return PendingIdentification.Failure.Reason.VENDOR_ERROR;
    }

    /** The answer a request keeps when the identification was not kept: the model's words and EOL's lineage. */
    private static PendingIdentification.Answer answerOf(MethodObserver methodObserver,
                                                         IdentificationOutcome.NotKept notKept) {
        ProposedAnswer answer = notKept.answer();
        return new PendingIdentification.Answer(notKept.reason().name(),
                answer == null ? null : deepestName(answer), answer == null ? null : answer.commonName(),
                notKept.modelNote(), notKept.addressSeen(), answer == null ? null : answer.evidence(),
                eolLineage(methodObserver, notKept));
    }

    /**
     * EOL's lineage for the answer it placed, root first, or null when EOL placed nothing (its placement is null when
     * EOL could not be asked, and an unplaced one has no lineage). A placed taxon without a lineage or its steps is
     * counted and handed on as not placed.
     */
    private static @Nullable List<String> eolLineage(MethodObserver methodObserver,
                                                     IdentificationOutcome.NotKept notKept) {
        if (notKept.placement() == null || !notKept.placement().isPlaced()) {
            return null;
        }
        if (methodObserver.state(s -> s
                .notNull(notKept.placement().lineage(), "placementLineage")
                .whenNotNull(notKept.placement().lineage(), c -> c
                        .notNull(notKept.placement().lineage().steps(), "placementSteps")))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return notKept.placement().lineage().steps().stream()
                .map(step -> step.canonicalName())
                .toList();
    }

    /** The deepest name the model proposed, or null when it proposed none. */
    private static @Nullable ScientificName deepestName(ProposedAnswer answer) {
        return answer.lineage().deepestFirst().stream().findFirst().map(Map.Entry::getValue).map(ScientificName::of)
                .orElse(null);
    }

    /**
     * Stops the worker when the app stops: takes no new request and interrupts every thread. A request queued for a
     * permit was never claimed and waits, unclaimed, for the sweep after the restart, even when a stopping request
     * frees a permit for it first. A request whose model call is
     * interrupted gives its claim back ({@code releaseClaim}) and waits too; its charge is given back with the failed
     * call. Waits a few seconds for the threads to finish their writes.
     */
    @Override
    public void close() {
        MethodObserver methodObserver = observer.forMethod("close");
        threads.shutdownNow();
        try {
            if (!threads.awaitTermination(CLOSE_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                methodObserver.refused("threadsStopped").observe(Level.WARN);
            }
        } catch (InterruptedException e) {
            methodObserver.noticeError("threadsAwait", e, Handling.SWALLOWED);
            Thread.currentThread().interrupt();
        }
    }
}
