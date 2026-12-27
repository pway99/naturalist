package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.data.Pages;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.events.DomainEvents;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Tries again, discards, resumes and purges a naturalist's identification requests. A retry is a submit: it meets the
 * same cap and publishes the request again; nothing is identified here.
 */
@DomainService
class EcologyPendingIdentificationCommandImpl implements JournalCommand.PendingIdentificationCommand {

    private static final Observer observer = Observer.forClass(EcologyPendingIdentificationCommandImpl.class);
    /** Rows read per page by the upkeep jobs. */
    private static final int PAGE_SIZE = 100;
    private final JournalRepository.PendingIdentificationRepository requests;
    private final EcologyPendingIdentifications pendingIdentifications;
    private final DomainEvents events;

    EcologyPendingIdentificationCommandImpl(JournalRepository.PendingIdentificationRepository requests,
                                            EcologyPendingIdentifications pendingIdentifications,
                                            DomainEvents events) {
        this.requests = requests;
        this.pendingIdentifications = pendingIdentifications;
        this.events = events;
    }

    @Override
    public PendingIdentificationId retry(NaturalistName viewer, PendingIdentificationId id, String target,
                                         @Nullable ImageUpload newPhoto) {
        MethodObserver methodObserver = observer.forMethod("retry");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notBlank(target, "target")
                .whenNotNull(target, c -> c.maxLength(target.strip(), IdentifyRow.MAX_TARGET_LENGTH, "target"))
                .valueObjectOrNull(newPhoto, "newPhoto"))
                .throwWhenInvalid();
        Optional<PendingIdentification> found = requests.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().naturalist()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        PendingIdentification stored = found.get();
        methodObserver.state(s -> s.namedEntity(stored, "request")).throwWhenInvalid();
        // only a settled request is asked about again; one whose photo showed an address needs a new photo
        methodObserver.state(s -> s
                .isTrue(!stored.waiting(), "settled")
                .isTrue(stored.photo() != null || newPhoto != null, "photoGiven"))
                .throwWhenInvalid();
        pendingIdentifications.requireBelowCap(viewer);
        FileName photo = newPhoto == null
                ? stored.photo()
                : pendingIdentifications.storePhoto(newPhoto.withoutMetadata());
        // a new submit: waiting again, unclaimed, its answer or failure gone, and its 30 days counted from now
        PendingIdentification again = new PendingIdentification(stored.id(), stored.naturalist(), stored.searched(),
                stored.interactions(), stored.observedOn(), stored.zone(), stored.subZone(), stored.area(),
                stored.notes(), target.strip(), stored.count(), stored.stage(), stored.location(), stored.correcting(),
                photo, PendingIdentification.Status.WAITING, pendingIdentifications.now(), null, null, null);
        pendingIdentifications.resubmit(again, newPhoto != null);
        if (newPhoto != null && stored.photo() != null) {
            pendingIdentifications.deletePhoto(stored.photo());
        }
        return again.id();
    }

    @Override
    public void discard(NaturalistName viewer, PendingIdentificationId id) {
        MethodObserver methodObserver = observer.forMethod("discard");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<PendingIdentification> found = requests.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().naturalist()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        PendingIdentification stored = found.get();
        remove(stored);
    }

    @Override
    public void resume() {
        MethodObserver methodObserver = observer.forMethod("resume");
        Instant staleBefore = pendingIdentifications.now().minus(STALE_CLAIM);
        // every id is read before any is published: a worker that claims one as it hears it moves it out of the pages
        List<PendingIdentificationId> claimable = Pages.stream(PAGE_SIZE, page -> {
            methodObserver.state(s -> s
                    .criteria(page, "page"))
                    .throwWhenInvalid();
            return requests.claimable(staleBefore, page);
        })
                .filter(methodObserver.validState(Level.WARN, (s, request) -> s.namedEntity(request, "request")))
                .map(PendingIdentification::id)
                .toList();
        claimable.forEach(id -> events.publish(new IdentificationSubmitted(id)));
    }

    @Override
    public void purgeSettled(Instant before) {
        MethodObserver methodObserver = observer.forMethod("purgeSettled");
        methodObserver.arguments(i -> i.notNull(before, "before")).throwWhenInvalid();
        // read whole before any row goes, so the deletes do not shift the pages under the read
        List<PendingIdentification> settled = Pages.stream(PAGE_SIZE, page -> {
            methodObserver.state(s -> s
                    .criteria(page, "page"))
                    .throwWhenInvalid();
            return requests.settledBefore(before, page);
        })
                .toList();
        for (PendingIdentification request : settled) {
            purge(methodObserver, request);
        }
    }

    /**
     * One settled request of a purge, deleted only while it is still settled, then its photo. A request retried since
     * the read is waiting again with its photo and is left as it is, counted at INFO; one that cannot be removed is
     * counted and left for the next purge.
     */
    private void purge(MethodObserver methodObserver, PendingIdentification request) {
        boolean deleted;
        try {
            deleted = requests.deleteSettled(request.id());
        } catch (RuntimeException e) {
            methodObserver.noticeError("requestDelete", e, Handling.SWALLOWED);
            return;
        }
        if (!deleted) {
            methodObserver.refused("requestSettled").observe(Level.INFO);
            return;
        }
        if (request.photo() != null) {
            pendingIdentifications.deletePhoto(request.photo());
        }
    }

    /** Deletes the request, then its photo; a photo that cannot be deleted is counted and left behind. */
    private void remove(PendingIdentification request) {
        requests.delete(request.id());
        if (request.photo() != null) {
            pendingIdentifications.deletePhoto(request.photo());
        }
    }
}
