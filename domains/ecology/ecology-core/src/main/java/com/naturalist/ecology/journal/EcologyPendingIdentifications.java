package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * What every identification submit shares (a new request, a correction, a retry): the cap on waiting requests, the
 * stored photo in its own image-store space, and the request written and then published for the worker. Refusals and
 * failures are counted here, under the step they happened in.
 */
@DomainService
class EcologyPendingIdentifications {

    private static final Observer observer = Observer.forClass(EcologyPendingIdentifications.class);

    /** The image-store space a request's photo waits in until its answer settles it. */
    static final String PHOTO_SPACE = JournalSettings.PENDING_PHOTO_SPACE;

    private final JournalRepository.PendingIdentificationRepository requests;
    private final ImageStore imageStore;
    private final DomainEvents events;
    private final Clock clock;

    EcologyPendingIdentifications(JournalRepository.PendingIdentificationRepository requests, ImageStore imageStore,
                                  DomainEvents events, Clock clock) {
        this.requests = Objects.requireNonNull(requests, "requests");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    Instant now() {
        return clock.instant();
    }

    /**
     * Refuses a submit while the naturalist has {@link JournalCommand.PendingIdentificationCommand#MAX_WAITING}
     * requests waiting ({@code fewerThanMaxWaiting}), before anything is stored.
     *
     * @throws TooManyPendingIdentificationsException when the cap is reached
     */
    void requireBelowCap(NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("requireBelowCap");
        methodObserver.arguments(i -> i.entityName(naturalist, "naturalist")).throwWhenInvalid();
        Integer waiting = requests.countWaiting(naturalist);
        methodObserver.state(s -> s.notNull(waiting, "waiting")).throwWhenInvalid();
        // a soft cap: checked, then inserted, with no lock between, so two submits at once may both pass
        methodObserver.state(s -> s
                .atMost(waiting, JournalCommand.PendingIdentificationCommand.MAX_WAITING - 1, "fewerThanMaxWaiting"))
                .throwWhenInvalid(TooManyPendingIdentificationsException::new);
    }

    /**
     * Stores the photo, already stripped of its metadata, in {@link #PHOTO_SPACE}, once the store has said it can keep
     * it: a photo it refuses is refused here, before anything is written.
     */
    FileName storePhoto(ImageUpload stripped) {
        observer.arguments("storePhoto", i -> i.valueObject(stripped, "stripped")).throwWhenInvalid();
        imageStore.requireStorable(stripped);
        return imageStore.store(PHOTO_SPACE, stripped);
    }

    /**
     * Writes the new request, then publishes it for the worker. A refused request or a failed write deletes the photo
     * stored for it and is rethrown: nothing is left waiting that no request refers to.
     */
    void submitNew(PendingIdentification request) {
        MethodObserver methodObserver = observer.forMethod("submitNew");
        try {
            methodObserver.arguments(i -> i.namedEntity(request, "request")).throwWhenInvalid();
            requests.insert(request);
        } catch (RuntimeException e) {
            methodObserver.noticeError("requestInsert", e, Handling.RETHROWN);
            if (request != null && request.photo() != null) {
                deletePhoto(request.photo());
            }
            throw e;
        }
        events.publish(new IdentificationSubmitted(request.id()));
    }

    /**
     * Writes the request again, as {@code WAITING}, then publishes it for the worker; the write is made only while the
     * stored request is settled, so of two retries at once one wins. A refused request, a failed write or a request
     * already waiting again deletes {@code newPhoto} when one was stored for it; the last is refused as a retry of a
     * waiting request is ({@code settled}).
     */
    void resubmit(PendingIdentification request, Boolean newPhoto) {
        MethodObserver methodObserver = observer.forMethod("resubmit");
        boolean written;
        try {
            methodObserver.arguments(i -> i
                    .namedEntity(request, "request")
                    .notNull(newPhoto, "newPhoto"))
                    .throwWhenInvalid();
            written = requests.resubmit(request);
        } catch (RuntimeException e) {
            methodObserver.noticeError("requestUpdate", e, Handling.RETHROWN);
            deleteNewPhoto(request, newPhoto);
            throw e;
        }
        if (!written) {
            deleteNewPhoto(request, newPhoto);
        }
        methodObserver.state(s -> s.isTrue(written, "settled")).throwWhenInvalid();
        events.publish(new IdentificationSubmitted(request.id()));
    }

    private void deleteNewPhoto(PendingIdentification request, Boolean newPhoto) {
        if (Boolean.TRUE.equals(newPhoto) && request != null && request.photo() != null) {
            deletePhoto(request.photo());
        }
    }

    /** Deletes a request's photo; a name that is not valid, or a delete that fails, is counted and never thrown. */
    void deletePhoto(FileName photo) {
        MethodObserver methodObserver = observer.forMethod("deletePhoto");
        if (methodObserver.arguments(i -> i.namedValue(photo, "photo")).observe(Level.WARN).isNotValid()) {
            return;
        }
        try {
            imageStore.delete(PHOTO_SPACE, photo);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("photoDelete", deleteFailure, Handling.SWALLOWED);
        }
    }
}
