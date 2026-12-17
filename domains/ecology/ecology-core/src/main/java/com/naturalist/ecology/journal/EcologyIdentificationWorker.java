package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.StoredImage;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.vision.UnreadableImageException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;
import java.util.function.UnaryOperator;

/**
 * Settles submitted identification requests in the background. On {@link IdentificationSubmitted} it starts a virtual
 * thread for the request, which waits for one of {@link #CONCURRENT} permits (as many as the
 * {@code vision.identification} bulkhead admits, so requests queue here instead of meeting a full bulkhead), claims the
 * request, reads its stored photo back and asks the model once through {@link IdentificationCommand#identify}. Then:
 *
 * <ul>
 *   <li>a kept answer becomes the sighting ({@link EcologySightingCommandImpl#recordKept}), and the request and its
 *       photo go; one that can no longer be recorded fails the request {@code NOT_RECORDABLE};</li>
 *   <li>an answer not kept, or refused {@code UNPLACEABLE}, settles the request {@code NOT_KEPT} with the model's words;
 *       a photo that revealed an address is deleted at once;</li>
 *   <li>a refusal for the budget, a timeout, an unusable photo or any other failure fails the request with its reason;
 *       a refusal for the rate or a busy bulkhead (refused before anything was charged) gives the claim back and the
 *       request waits for the next sweep.</li>
 * </ul>
 *
 * Every failure is noticed as swallowed: the request carries it to the naturalist, and nothing is retried on its own.
 * A request discarded while the model worked is left gone: nothing is written for it.
 */
@DomainService
class EcologyIdentificationWorker implements AutoCloseable {

    /** How many requests are worked at once: the {@code vision.identification} bulkhead's size. */
    static final int CONCURRENT = 2;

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
        Objects.requireNonNull(events, "events");
        this.requests = Objects.requireNonNull(requests, "requests");
        this.pendingIdentifications = Objects.requireNonNull(pendingIdentifications, "pendingIdentifications");
        this.sightingCommand = Objects.requireNonNull(sightingCommand, "sightingCommand");
        this.identificationCommand = Objects.requireNonNull(identificationCommand, "identificationCommand");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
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
        try {
            permits.acquire();
        } catch (InterruptedException e) {
            // shut down while queued: the request is unclaimed and waits for the next sweep
            observer.noticeError("workWithPermit", "permitAcquire", e, Handling.SWALLOWED);
            Thread.currentThread().interrupt();
            return;
        }
        try {
            work(id);
        } catch (RuntimeException e) {
            // the request's own reads and writes failed: it stays waiting, and a sweep resumes it once its claim is stale
            observer.noticeError("workWithPermit", "requestWork", e, Handling.SWALLOWED);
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
            // nothing was asked of the model, so the request just read is still the one to settle
            requests.update(request.asFailed(failure(PendingIdentification.Failure.Reason.PHOTO_UNUSABLE)));
            return;
        }
        IdentificationOutcome outcome;
        try {
            outcome = identificationCommand.identify(photo.get(),
                    new ImageMetadata(request.location(), request.observedOn()), request.naturalist(),
                    request.target(), null, request.area());
        } catch (IdentificationRefused refused) {
            methodObserver.noticeError("identify", refused, Handling.SWALLOWED);
            answerRefusal(methodObserver, id, refused);
            return;
        } catch (RuntimeException e) {
            methodObserver.noticeError("identify", e, Handling.SWALLOWED);
            settle(methodObserver, id, waiting -> waiting.asFailed(failure(reasonFor(e))));
            return;
        }
        if (methodObserver.state(s -> s.valueObject(outcome, "outcome")).observe(Level.WARN).isNotValid()) {
            // the pipeline answered something it should not: the naturalist sees it as the vendor's failure
            settle(methodObserver, id, waiting -> waiting.asFailed(failure(PendingIdentification.Failure.Reason
                    .VENDOR_ERROR)));
            return;
        }
        switch (outcome) {
            case IdentificationOutcome.Received received -> recordKept(methodObserver, id, received, photo.get());
            case IdentificationOutcome.NotKept notKept -> {
                methodObserver.refused("identificationKept").observe(Level.INFO);
                settleNotKept(methodObserver, id, answerOf(methodObserver, notKept));
            }
        }
    }

    /**
     * Writes the kept answer's sighting, then deletes the request and its waiting photo; the sighting keeps its own
     * copy. A request that can no longer be recorded fails {@code NOT_RECORDABLE} and keeps its photo for a retry.
     */
    private void recordKept(MethodObserver methodObserver, PendingIdentificationId id,
                            IdentificationOutcome.Received received, ImageUpload photo) {
        Optional<PendingIdentification> current = stillPresent(methodObserver, id);
        if (current.isEmpty()) {
            return;
        }
        try {
            sightingCommand.recordKept(methodObserver, current.get(), received, photo);
        } catch (InvariantViolationException notRecordable) {
            methodObserver.noticeError("sightingRecord", notRecordable, Handling.SWALLOWED);
            requests.update(current.get().asFailed(failure(PendingIdentification.Failure.Reason.NOT_RECORDABLE)));
            return;
        }
        requests.delete(id);
        FileName waitingPhoto = current.get().photo();
        if (waitingPhoto != null) {
            pendingIdentifications.deletePhoto(methodObserver, waitingPhoto);
        }
    }

    /** A refusal of the pipeline's own, settled by its reason; a refusal before any charge leaves the request waiting. */
    private void answerRefusal(MethodObserver methodObserver, PendingIdentificationId id,
                               IdentificationRefused refused) {
        switch (refused.reason()) {
            case UNPLACEABLE -> settleNotKept(methodObserver, id, new PendingIdentification.Answer(
                    IdentificationRefused.Reason.UNPLACEABLE.name(), null, null, null, null, null, null));
            case BUDGET_EXHAUSTED -> settle(methodObserver, id, waiting -> waiting.asFailed(
                    new PendingIdentification.Failure(PendingIdentification.Failure.Reason.BUDGET_EXHAUSTED,
                            StringUtils.defaultIfBlank(refused.detail(), null), refused.resetAt())));
            // refused before the reservation, so nothing was charged: the next sweep tries again
            case RATE_LIMITED, BUSY -> requests.releaseClaim(id);
        }
    }

    /** Settles the request not kept; a photo that revealed an address is deleted at once and never kept for a retry. */
    private void settleNotKept(MethodObserver methodObserver, PendingIdentificationId id,
                               PendingIdentification.Answer answer) {
        if (!PendingIdentification.REVEALS_ADDRESS.equals(answer.reason())) {
            settle(methodObserver, id, waiting -> waiting.asNotKept(answer));
            return;
        }
        Optional<PendingIdentification> settled = settle(methodObserver, id,
                waiting -> waiting.asNotKept(answer).withPhoto(null));
        settled.map(PendingIdentification::photo)
                .ifPresent(photo -> pendingIdentifications.deletePhoto(methodObserver, photo));
    }

    /**
     * Writes {@code change} of the request as it stands now, unless it was discarded while the model worked. Answers
     * the request as it stood before the change, or empty when it is gone.
     */
    private Optional<PendingIdentification> settle(MethodObserver methodObserver, PendingIdentificationId id,
                                                   UnaryOperator<PendingIdentification> change) {
        Optional<PendingIdentification> current = stillPresent(methodObserver, id);
        current.ifPresent(request -> requests.update(change.apply(request)));
        return current;
    }

    /**
     * The request read again after the model answered; one discarded meanwhile is counted at INFO and answers empty.
     */
    @SuppressRepeatedSelect(reason = "The request was read before the model call; it is read again after it, up to a "
            + "minute later, because the naturalist may have discarded it meanwhile and nothing may be written for a "
            + "discarded request. A second read of one row by time, not a fan-out.")
    private Optional<PendingIdentification> stillPresent(MethodObserver methodObserver, PendingIdentificationId id) {
        Optional<PendingIdentification> current = requests.getByName(id);
        if (current.isEmpty()) {
            methodObserver.refused("requestStillPresent").observe(Level.INFO);
        }
        return current;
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
            methodObserver.noticeError("photoRead", e, Handling.SWALLOWED);
            return Optional.empty();
        }
        if (stored.isEmpty()) {
            methodObserver.refused("photoPresent").observe(Level.WARN);
            return Optional.empty();
        }
        try {
            return Optional.of(ImageUpload.of(stored.get().readAllBytes()));
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoRead", e, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    private static PendingIdentification.Failure failure(PendingIdentification.Failure.Reason reason) {
        return new PendingIdentification.Failure(reason, null, null);
    }

    /**
     * Why a failed identification failed: a timeout anywhere in its causes (the resilience adapter wraps the
     * {@link TimeoutException}), a photo the store or the vision adapter refused, else the vendor's failure.
     */
    private static PendingIdentification.Failure.Reason reasonFor(RuntimeException e) {
        if (e instanceof ImageRefusedException || e instanceof UnreadableImageException) {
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
    private static @Nullable String deepestName(ProposedAnswer answer) {
        return answer.lineage().deepestFirst().stream().findFirst().map(Map.Entry::getValue).orElse(null);
    }

    /**
     * Takes no new request; one being worked finishes or ends with the process. A request left claimed is resumed by
     * a sweep once its claim is stale, and one never claimed by the next sweep.
     */
    @Override
    public void close() {
        threads.shutdown();
    }
}
