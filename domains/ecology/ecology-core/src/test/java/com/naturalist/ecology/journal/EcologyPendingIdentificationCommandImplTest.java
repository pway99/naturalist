package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A naturalist's identification requests once submitted: try again, discard, resume and purge. */
class EcologyPendingIdentificationCommandImplTest {

    private static final Observer observer = Observer.forClass(EcologyPendingIdentificationCommandImplTest.class);
    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");
    private static final String PENDING_SPACE = "identification-pending";
    private static final PendingIdentificationId WAITING = TestEcologyIdentifiers.PendingIdentifications.Waiting.id;
    private static final PendingIdentificationId NOT_KEPT = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;
    private static final PendingIdentificationId FAILED = TestEcologyIdentifiers.PendingIdentifications.Failed.id;
    private static final PendingIdentificationId DELIA_WAITING =
            TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    EcologyRecordingImageStore store = new EcologyRecordingImageStore(
            new FilesystemImageStore(newImageRoot(), Resilience.noOp()));
    @Fake
    ImageStore imageStore = store;
    // unscripted: any identification fails the test, and calls() counts the attempts
    EcologyScriptedIdentificationCommand identification = new EcologyScriptedIdentificationCommand();
    @Fake
    IdentificationCommand identificationCommand = identification;
    @Fake
    DomainEvents events = DomainEvents.immediate();
    @Wired
    JournalCommand journalCommand;
    @Wired
    JournalQuery query;
    @Wired
    JournalRepository.PendingIdentificationRepository repository;
    @Wired
    EcologyPendingIdentifications pendingIdentifications;

    private final List<IdentificationSubmitted> published = new ArrayList<>();

    @Test
    void retryReusesTheStoredPhoto() {
        PendingIdentificationId id = submit(PATRICK);
        PendingIdentification submitted = repository.getByName(id).orElseThrow();
        repository.update(submitted.withAttemptedAt(WHEN).asNotKept(new PendingIdentification.Answer("NOT_FOUND",
                null, null, "I see only a leaf.", null, null, null)));
        events.subscribe(IdentificationSubmitted.class, published::add);

        PendingIdentificationId retried = journalCommand.identifications().retry(PATRICK, id, " the moth ", null);

        assertThat(retried).isEqualTo(id);
        PendingIdentification again = query.identifications().forNaturalistAndId(PATRICK, id).orElseThrow();
        assertThat(again.status()).isEqualTo(PendingIdentification.Status.WAITING);
        assertThat(again.target()).isEqualTo("the moth");
        assertThat(again.answer()).isNull();
        assertThat(again.attemptedAt()).as("a new attempt, unclaimed").isNull();
        assertThat(again.photo()).isEqualTo(submitted.photo());
        assertThat(store.read(PENDING_SPACE, again.photo())).isPresent();
        assertThat(store.deleted).isEmpty();
        assertThat(published).containsExactly(new IdentificationSubmitted(id));
        assertThat(identification.calls()).isZero();
    }

    @Test
    void retry_withANewPhoto_replacesTheStoredOne() {
        PendingIdentificationId id = submit(PATRICK);
        PendingIdentification submitted = repository.getByName(id).orElseThrow();
        repository.update(submitted.asFailed(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.TIMED_OUT, null, null)));

        journalCommand.identifications().retry(PATRICK, id, "the moth", photo());

        PendingIdentification again = repository.getByName(id).orElseThrow();
        assertThat(again.status()).isEqualTo(PendingIdentification.Status.WAITING);
        assertThat(again.failure()).isNull();
        assertThat(again.photo()).isNotEqualTo(submitted.photo());
        assertThat(store.read(PENDING_SPACE, again.photo())).isPresent();
        assertThat(store.deleted).containsExactly(submitted.photo());
    }

    @Test
    void retryNeedsANewPhotoAfterRevealsAddress() {
        PendingIdentificationId id = PendingIdentificationId.create();
        repository.insert(new PendingIdentification(id, PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                "the bee", null, null, null, null, null, PendingIdentification.Status.NOT_KEPT, WHEN, WHEN,
                new PendingIdentification.Answer(PendingIdentification.REVEALS_ADDRESS, null, null, null,
                        "12 Garden Lane", null, null), null));
        events.subscribe(IdentificationSubmitted.class, published::add);

        assertThatThrownBy(() -> journalCommand.identifications().retry(PATRICK, id, "the bee", null))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(nte.counts().violations("EcologyPendingIdentificationCommandImpl.retry.photoGiven")).hasSize(1);
        assertThat(repository.getByName(id).orElseThrow().status())
                .isEqualTo(PendingIdentification.Status.NOT_KEPT);
        assertThat(published).isEmpty();

        journalCommand.identifications().retry(PATRICK, id, "the bee", photo());

        PendingIdentification again = repository.getByName(id).orElseThrow();
        assertThat(again.status()).isEqualTo(PendingIdentification.Status.WAITING);
        assertThat(again.photo()).isNotNull();
        assertThat(store.read(PENDING_SPACE, again.photo())).isPresent();
        assertThat(published).containsExactly(new IdentificationSubmitted(id));
    }

    @Test
    void retry_ofAWaitingRequest_isRefused() {
        assertThatThrownBy(() -> journalCommand.identifications().retry(PATRICK, WAITING, "the larva", null))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(nte.counts().violations("EcologyPendingIdentificationCommandImpl.retry.settled")).hasSize(1);
    }

    /** Two retries at once: the one that loses finds the request waiting again, so its new photo goes. */
    @Test
    void retry_racedByAnotherRetry_deletesItsNewPhotoAndIsRefused() {
        PendingIdentification before = repository.getByName(FAILED).orElseThrow();
        PendingIdentification racing = before.withStatus(PendingIdentification.Status.WAITING).withFailure(null);
        store.afterStore = () -> repository.update(racing);
        events.subscribe(IdentificationSubmitted.class, published::add);

        assertThatThrownBy(() -> journalCommand.identifications().retry(PATRICK, FAILED, "the wasp", photo()))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyPendingIdentificationCommandImpl.retry.settled")).hasSize(1);
        assertThat(repository.getByName(FAILED)).contains(racing);
        assertThat(store.stored).hasSize(1);
        assertThat(store.deleted).as("the losing retry's new photo, not the stored one")
                .containsExactly(store.stored.getFirst());
        assertThat(store.read(PENDING_SPACE, store.stored.getFirst())).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void submitNew_aRefusedRequest_deletesItsStoredPhoto() {
        FileName stored = store.store(PENDING_SPACE, photo());
        PendingIdentification refused = waitingRequest(stored).withTarget(" ");

        MethodObserver methodObserver = observer.forMethod("submitNew_aRefusedRequest_deletesItsStoredPhoto");

        assertThatThrownBy(() -> pendingIdentifications.submitNew(methodObserver, refused))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(repository.getByName(refused.id())).isEmpty();
        assertThat(store.deleted).containsExactly(stored);
        assertThat(store.read(PENDING_SPACE, stored)).isEmpty();
    }

    @Test
    void resubmit_aRefusedRequest_deletesItsNewPhoto() {
        FileName stored = store.store(PENDING_SPACE, photo());
        PendingIdentification refused = waitingRequest(stored).withTarget(" ");

        MethodObserver methodObserver = observer.forMethod("resubmit_aRefusedRequest_deletesItsNewPhoto");

        assertThatThrownBy(() -> pendingIdentifications.resubmit(methodObserver, refused, true))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(store.deleted).containsExactly(stored);
        assertThat(store.read(PENDING_SPACE, stored)).isEmpty();
    }

    @Test
    void retry_countsAgainstTheWaitingCap() {
        // Patrick's fixtures hold one waiting request: two more make three
        submit(PATRICK);
        submit(PATRICK);

        assertThatThrownBy(() -> journalCommand.identifications().retry(PATRICK, NOT_KEPT, "the bee", photo()))
                .isInstanceOf(TooManyPendingIdentificationsException.class);

        assertThat(repository.getByName(NOT_KEPT).orElseThrow().status())
                .isEqualTo(PendingIdentification.Status.NOT_KEPT);
        assertThat(store.stored).as("the refused retry stored no photo").hasSize(2);
    }

    @Test
    void discardDeletesRowAndPhoto() {
        PendingIdentificationId id = submit(PATRICK);
        FileName photo = repository.getByName(id).orElseThrow().photo();

        journalCommand.identifications().discard(PATRICK, id);

        assertThat(repository.getByName(id)).isEmpty();
        assertThat(store.deleted).containsExactly(photo);
        assertThat(store.read(PENDING_SPACE, photo)).isEmpty();
    }

    @Test
    void discard_photoThatCannotBeDeleted_isNoticedAndTheRowStillGoes() {
        PendingIdentificationId id = submit(PATRICK);
        FileName photo = repository.getByName(id).orElseThrow().photo();
        store.deleteFailure = new UncheckedIOException(new IOException("The disk is read-only."));

        journalCommand.identifications().discard(PATRICK, id);

        assertThat(repository.getByName(id)).isEmpty();
        assertThat(store.read(PENDING_SPACE, photo)).as("the file is left behind").isPresent();
        assertThat(nte.counts().checks("EcologyPendingIdentificationCommandImpl.discard.photoDelete"))
                .filteredOn(count -> "swallowed".equals(count.handling())
                        && "UncheckedIOException".equals(count.exception()))
                .hasSize(1);
    }

    @Test
    void otherNaturalistCannotRetryOrDiscard() {
        PendingIdentification before = repository.getByName(NOT_KEPT).orElseThrow();

        assertThatThrownBy(() -> journalCommand.identifications().retry(DELIA, NOT_KEPT, "the bee", null))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> journalCommand.identifications().discard(DELIA, NOT_KEPT))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> journalCommand.identifications().discard(PATRICK,
                TestEcologyIdentifiers.NotFound.pending))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(repository.getByName(NOT_KEPT)).contains(before);
        assertThat(store.deleted).isEmpty();
        assertThat(query.identifications().forNaturalistAndId(DELIA, NOT_KEPT)).isEmpty();
    }

    @Test
    void forNaturalist_answersOnlyTheNaturalistsOwn() {
        assertThat(query.identifications().forNaturalist(PATRICK, PageRequest.console(0)).stream()
                .map(PendingIdentification::id).toList())
                .containsExactly(FAILED, NOT_KEPT, WAITING);
        assertThat(query.identifications().forNaturalist(DELIA, PageRequest.console(0)).stream()
                .map(PendingIdentification::id).toList())
                .containsExactly(DELIA_WAITING);
    }

    @Test
    void resume_publishesEveryClaimableRequestAndClaimsNone() {
        PendingIdentificationId fresh = submit(PATRICK);
        Instant now = Instant.now();
        repository.claim(fresh, now, now.minus(Duration.ofMinutes(10)));
        events.subscribe(IdentificationSubmitted.class, published::add);

        journalCommand.identifications().resume();

        // the fixtures' claim is long stale and Delia's is unclaimed; the fresh claim still holds
        assertThat(published).containsExactlyInAnyOrder(new IdentificationSubmitted(WAITING),
                new IdentificationSubmitted(DELIA_WAITING));
        assertThat(repository.getByName(DELIA_WAITING).orElseThrow().attemptedAt()).isNull();
    }

    @Test
    void purgeSettledKeepsWaitingRows() {
        journalCommand.identifications().purgeSettled(Instant.parse("2026-05-01T00:00:00Z"));

        assertThat(repository.getByName(NOT_KEPT)).isEmpty();
        assertThat(repository.getByName(FAILED)).isEmpty();
        assertThat(repository.getByName(WAITING)).isPresent();
        assertThat(repository.getByName(DELIA_WAITING)).isPresent();
    }

    @Test
    void purgeSettled_keepsRequestsSettledSinceTheBound() {
        journalCommand.identifications().purgeSettled(Instant.parse("2026-04-08T12:00:00Z"));

        assertThat(repository.getByName(NOT_KEPT)).isEmpty();
        assertThat(repository.getByName(FAILED)).as("submitted after the bound").isPresent();
    }

    /** A settled request retried between the purge's read and its delete is waiting again, and keeps its photo. */
    @Test
    void purgeSkipsARowRetriedSinceTheRead() {
        FileName notKeptPhoto = repository.getByName(NOT_KEPT).orElseThrow().photo();
        PendingIdentification failed = repository.getByName(FAILED).orElseThrow();
        PendingIdentification retried = failed.withStatus(PendingIdentification.Status.WAITING).withFailure(null);
        // the purge reads both settled fixtures, deletes the older one, and the newer is retried as its photo goes
        store.beforeDelete = () -> repository.update(retried);

        journalCommand.identifications().purgeSettled(Instant.parse("2026-05-01T00:00:00Z"));

        assertThat(repository.getByName(NOT_KEPT)).isEmpty();
        assertThat(repository.getByName(FAILED)).contains(retried);
        assertThat(store.deleted).as("the retried request keeps its photo").containsExactly(notKeptPhoto);
        assertThat(nte.counts().violations("EcologyPendingIdentificationCommandImpl.purgeSettled.requestSettled"))
                .hasSize(1)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("info"));
    }

    private PendingIdentification waitingRequest(FileName photo) {
        return new PendingIdentification(PendingIdentificationId.create(), PATRICK, List.of(), List.of(), WHEN, null,
                null, null, null, "the bee", null, null, null, null, photo, PendingIdentification.Status.WAITING,
                WHEN, null, null, null);
    }

    private PendingIdentificationId submit(NaturalistName naturalist) {
        return journalCommand.sightings().recordIdentified(naturalist, List.of(), List.of(), WHEN, null, null, null,
                null, IdentifyRow.of(photo(), "the insect on the flower", null, null));
    }

    private static ImageUpload photo() {
        return ImageUpload.of(ImageFixtures.decodableJpeg());
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-pending-identification");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
