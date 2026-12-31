package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.taxonomy.ScientificName;
import java.nio.file.Files;
import java.io.IOException;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchResults;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ImageMetadata;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.UnreadablePhotoException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.Visibility;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The background worker that settles a submitted identification request: it claims the request, asks the model about
 * the stored photo, and turns the answer into a sighting, a not-kept request or a failed one.
 */
class EcologyIdentificationWorkerTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");
    private static final String PENDING_SPACE = "identification-pending";
    private static final Identification IDENTIFICATION =
            new Identification(0.9, "Banded abdomen and pollen baskets.", List.of());

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    FailingCatalog failingCatalog = new FailingCatalog(EcologyTestCatalog.create());
    @Fake
    Catalog catalog = failingCatalog;
    @Fake(ImageStore.class)
    ImageStoreMock store = new ImageStoreMock();
    EcologyScriptedIdentificationCommand identification = new EcologyScriptedIdentificationCommand();
    @Fake
    IdentificationCommand identificationCommand = identification;
    @Fake
    DomainEvents events = DomainEvents.immediate();
    @Wired
    EcologyIdentificationWorker worker;
    @Wired
    JournalCommand.SightingCommand command;
    @Wired
    JournalQuery query;
    @Wired
    JournalRepository.PendingIdentificationRepository repository;
    @Wired
    JournalRepository.SightingRepository sightingRepository;
    @Wired
    PhotoQuery photoQuery;

    @Test
    void received_recordsTheSightingAndDeletesTheRequest() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                TestZoneIdentifiers.Zone.Backyard.id, null);
        Set<SightingId> before = sightingsShowing(EcologyFixtureRefs.HONEY_BEE);

        worker.work(request.id());

        assertThat(identification.calls()).isEqualTo(1);
        assertThat(identification.lastMetadata()).isEqualTo(new ImageMetadata("on the flower head", WHEN));
        assertThat(repository.getByName(request.id())).as("the request is settled by the sighting").isEmpty();
        Set<SightingId> recorded = new HashSet<>(sightingsShowing(EcologyFixtureRefs.HONEY_BEE));
        recorded.removeAll(before);
        assertThat(recorded).hasSize(1);
        SightingId id = recorded.iterator().next();
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        assertThat(stored.observedBy()).isEqualTo(PATRICK);
        assertThat(stored.participants()).containsExactly(
                new Participant(EcologyFixtureRefs.BORAGE, null, null),
                new Participant(EcologyFixtureRefs.HONEY_BEE, 3, "adult"));
        assertThat(stored.identification()).isEqualTo(IDENTIFICATION);
        assertThat(stored.observedOn()).isEqualTo(WHEN);
        assertThat(stored.zone()).isEqualTo(TestZoneIdentifiers.Zone.Backyard.id);
        assertThat(stored.notes()).isEqualTo("On the borage.");
        List<SightingPhoto> photos = query.photos().forSightings(Set.of(id)).stream().toList();
        assertThat(photos).singleElement()
                .satisfies(photo -> assertThat(photo.shows()).containsExactly(EcologyFixtureRefs.HONEY_BEE));
        Photo kept = photoQuery.byId(photos.getFirst().photo()).orElseThrow();
        assertThat(kept.owner()).isEqualTo(PATRICK);
        assertThat(kept.visibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, kept.file())).isPresent();
        assertThat(store.deleted()).as("the waiting photo goes once the sighting has its own").contains(request.photo());
        assertThat(store.read(PENDING_SPACE, request.photo())).isEmpty();
    }

    @Test
    void received_correctingASighting_correctsIt() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting before = query.sightings().getByName(id).orElseThrow();
        identification.answer(received(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL));
        PendingIdentification request = waiting(before.participants(), before.zone(), id)
                .withNotes("A swallowtail came too.");
        repository.update(request);

        worker.work(request.id());

        Sighting corrected = query.sightings().getByName(id).orElseThrow();
        assertThat(corrected.notes()).isEqualTo("A swallowtail came too.");
        assertThat(corrected.participants())
                .extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE,
                        EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
        assertThat(corrected.identification()).isEqualTo(IDENTIFICATION);
        assertThat(query.photos().forSightings(Set.of(id)).stream()
                .filter(photo -> photo.shows().contains(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL))
                .toList()).hasSize(1);
        assertThat(repository.getByName(request.id())).isEmpty();
    }

    @Test
    void keptButNotRecordableFails() {
        // the zone the form named is gone by the time the model answers
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), TestZoneIdentifiers.Zone.NotFound.id, null);
        Set<SightingId> before = sightingsShowing(EcologyFixtureRefs.HONEY_BEE);

        worker.work(request.id());

        assertThat(failure(request.id()).reason()).isEqualTo(PendingIdentification.Failure.Reason.NOT_RECORDABLE);
        assertThat(sightingsShowing(EcologyFixtureRefs.HONEY_BEE)).isEqualTo(before);
        assertThat(store.read(PENDING_SPACE, request.photo())).as("kept for a retry").isPresent();
        assertThat(store.deleted()).isEmpty();
    }

    @Test
    void keptButTheCorrectedSightingIsGone_fails() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), null, TestEcologyIdentifiers.NotFound.sighting);

        worker.work(request.id());

        assertThat(failure(request.id()).reason()).isEqualTo(PendingIdentification.Failure.Reason.NOT_RECORDABLE);
    }

    /** Charged once the model answered: a failing write fails the request, and no sweep asks the model again. */
    @Test
    void keptButTheWriteFails_failsNotRecordable_andIsNotIdentifiedAgain() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        // a searched participant, so the kept write asks the catalogue again before anything is written
        PendingIdentification request = waiting(List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)), null,
                null);
        failingCatalog.failure = new IllegalStateException("The catalogue is unreachable.");
        Set<SightingId> before = sightingsShowing(EcologyFixtureRefs.HONEY_BEE);

        worker.work(request.id());

        assertThat(failure(request.id()).reason()).isEqualTo(PendingIdentification.Failure.Reason.NOT_RECORDABLE);
        assertThat(repository.getByName(request.id()).orElseThrow().isClaimableAt(Instant.now().plusSeconds(3600)))
                .as("settled, so no sweep claims it").isFalse();
        assertThat(identification.calls()).isEqualTo(1);
        assertThat(sightingsShowing(EcologyFixtureRefs.HONEY_BEE)).isEqualTo(before);
        assertThat(store.read(PENDING_SPACE, request.photo())).as("kept for a retry").isPresent();
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.sightingRecord"))
                .filteredOn(count -> "swallowed".equals(count.handling())
                        && "IllegalStateException".equals(count.exception()))
                .hasSize(1);

        failingCatalog.failure = null;
        worker.work(request.id());
        assertThat(identification.calls()).as("a settled request is not identified again").isEqualTo(1);
    }

    @Test
    void notKept_settlesWithTheAnswer() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                paintedLady(), placement(), null, null));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        PendingIdentification settled = repository.getByName(request.id()).orElseThrow();
        assertThat(settled.status()).isEqualTo(PendingIdentification.Status.NOT_KEPT);
        assertThat(settled.answer()).isEqualTo(new PendingIdentification.Answer("NO_RECEIVER", ScientificName.of("Vanessa cardui"),
                "painted lady", null, null, "orange wings with black and white tips",
                List.of("Animalia", "Arthropoda", "Insecta")));
        assertThat(settled.photo()).isEqualTo(request.photo());
        assertThat(store.read(PENDING_SPACE, request.photo())).as("kept for a retry").isPresent();
    }

    @Test
    void notKept_modelNoteAndNoPlacement() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        assertThat(repository.getByName(request.id()).orElseThrow().answer()).isEqualTo(
                new PendingIdentification.Answer("NOT_FOUND", null, null, "I see only a leaf.", null, null, null));
    }

    @Test
    void revealsAddressDeletesThePhoto() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.REVEALS_ADDRESS, null,
                null, "12 Garden Lane", null));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        PendingIdentification settled = repository.getByName(request.id()).orElseThrow();
        assertThat(settled.status()).isEqualTo(PendingIdentification.Status.NOT_KEPT);
        assertThat(settled.answer().reason()).isEqualTo(PendingIdentification.REVEALS_ADDRESS);
        assertThat(settled.answer().addressSeen()).isEqualTo("12 Garden Lane");
        assertThat(settled.photo()).isNull();
        assertThat(store.deleted()).containsExactly(request.photo());
        assertThat(store.read(PENDING_SPACE, request.photo())).isEmpty();
    }

    @Test
    void unplaceable_isNotKept() {
        identification.refuse(new IdentificationRefused(IdentificationRefused.Reason.UNPLACEABLE, null, null));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        PendingIdentification settled = repository.getByName(request.id()).orElseThrow();
        assertThat(settled.status()).isEqualTo(PendingIdentification.Status.NOT_KEPT);
        assertThat(settled.answer()).isEqualTo(
                new PendingIdentification.Answer("UNPLACEABLE", null, null, null, null, null, null));
        assertThat(store.read(PENDING_SPACE, request.photo())).isPresent();
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.identificationKept"))
                .as("a not-kept answer, counted at INFO").hasSize(1)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.identify")).isEmpty();
    }

    @Test
    void budgetExhausted_failsWithItsLimitAndReset() {
        Instant resetAt = Instant.parse("2026-06-02T00:00:00Z");
        identification.refuse(new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED, "DAILY",
                resetAt));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        assertThat(failure(request.id())).isEqualTo(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.BUDGET_EXHAUSTED, "DAILY", resetAt));
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.withinBudget"))
                .as("a decision, counted at INFO").hasSize(1)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.identify")).isEmpty();
    }

    @Test
    void rateLimitedOrBusy_releasesTheClaimAndStaysWaiting() {
        for (IdentificationRefused.Reason reason : List.of(IdentificationRefused.Reason.RATE_LIMITED,
                IdentificationRefused.Reason.BUSY)) {
            identification.refuse(new IdentificationRefused(reason, null, null));
            PendingIdentification request = waiting(List.of(), null, null);

            worker.work(request.id());

            PendingIdentification after = repository.getByName(request.id()).orElseThrow();
            assertThat(after.status()).as(reason.name()).isEqualTo(PendingIdentification.Status.WAITING);
            assertThat(after.attemptedAt()).as("claimable again at once").isNull();
            assertThat(store.read(PENDING_SPACE, request.photo())).isPresent();
        }
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.identificationAdmitted"))
                .as("each deferral is observed, at INFO").hasSize(2)
                .allSatisfy(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.identify"))
                .as("a deferral is not a swallowed failure").isEmpty();
    }

    @Test
    void aCorrectionsRefusal_isAFaultAndFails() {
        List<IdentificationRefused.Reason> reasons = List.of(IdentificationRefused.Reason.UNKNOWN_PAGE,
                IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE, IdentificationRefused.Reason.NO_RECEIVER,
                IdentificationRefused.Reason.NEEDS_VISION);
        for (IdentificationRefused.Reason reason : reasons) {
            identification.refuse(new IdentificationRefused(reason, null, null));
            PendingIdentification request = waiting(List.of(), null, null);

            worker.work(request.id());

            assertThat(failure(request.id()).reason()).as(reason.name())
                    .isEqualTo(PendingIdentification.Failure.Reason.VENDOR_ERROR);
        }
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.identify"))
                .as("identify never raises a correction's refusal: each is noticed")
                .filteredOn(count -> "swallowed".equals(count.handling())
                        && "IdentificationRefused".equals(count.exception()))
                .hasSize(reasons.size());
    }

    @Test
    void timeout_failsTimedOut() {
        identification.fail(new IllegalStateException("Timeout 'vision.identification' exceeded its duration",
                new TimeoutException()));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        assertThat(failure(request.id())).isEqualTo(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.TIMED_OUT, null, null));
        assertThat(store.read(PENDING_SPACE, request.photo())).isPresent();
    }

    @Test
    void unusablePhoto_failsPhotoUnusable() {
        for (RuntimeException unusable : List.of(new ImageRefusedException("test", List.of()),
                new UnreadablePhotoException("No reader recognises the bytes.", new IllegalArgumentException()))) {
            identification.fail(unusable);
            PendingIdentification request = waiting(List.of(), null, null);

            worker.work(request.id());

            assertThat(failure(request.id()).reason()).as(unusable.getClass().getSimpleName())
                    .isEqualTo(PendingIdentification.Failure.Reason.PHOTO_UNUSABLE);
        }
    }

    @Test
    void storedPhotoGone_failsPhotoUnusableWithoutAskingTheModel() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), null, null);
        store.delete(PENDING_SPACE, request.photo());

        worker.work(request.id());

        assertThat(failure(request.id()).reason()).isEqualTo(PendingIdentification.Failure.Reason.PHOTO_UNUSABLE);
        assertThat(identification.calls()).isZero();
    }

    @Test
    void anyOtherFailure_failsVendorError() {
        identification.fail(new IllegalStateException("The vendor answered 529: overloaded."));
        PendingIdentification request = waiting(List.of(), null, null);

        worker.work(request.id());

        assertThat(failure(request.id())).isEqualTo(new PendingIdentification.Failure(
                PendingIdentification.Failure.Reason.VENDOR_ERROR, null, null));
        assertThat(nte.counts().checks("EcologyIdentificationWorker.work.identify"))
                .filteredOn(count -> "swallowed".equals(count.handling())
                        && "IllegalStateException".equals(count.exception()))
                .hasSize(1);
    }

    @Test
    void claimedRowIsNotWorkedTwice() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), null, null);
        Instant now = Instant.now();
        assertThat(repository.claim(request.id(), now, now.minus(Duration.ofMinutes(10)))).isTrue();
        PendingIdentification claimed = repository.getByName(request.id()).orElseThrow();

        worker.work(request.id());
        // a settled request is not worked either
        worker.work(TestEcologyIdentifiers.PendingIdentifications.NotKept.id);

        assertThat(identification.calls()).isZero();
        assertThat(repository.getByName(request.id())).contains(claimed);
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.requestClaimable")).hasSize(2);
    }

    @Test
    void discardedWhileTheModelWorks_writesNothing() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), null, null);
        identification.during(() -> repository.delete(request.id()));
        Set<SightingId> before = sightingsShowing(EcologyFixtureRefs.HONEY_BEE);

        worker.work(request.id());

        assertThat(sightingsShowing(EcologyFixtureRefs.HONEY_BEE)).isEqualTo(before);
        assertThat(repository.getByName(request.id())).isEmpty();
        assertThat(nte.counts().violations(
                "EcologyRecordKeptIdentificationTransaction.doExecute.requestStillPresent")).hasSize(1);
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.requestStillPresent")).hasSize(1);
        assertThat(store.stored()).as("no photo was added to a sighting").containsExactly(request.photo());
    }

    @Test
    void discardedWhileTheModelWorks_notKept_writesNothing() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));
        PendingIdentification request = waiting(List.of(), null, null);
        identification.during(() -> repository.delete(request.id()));

        worker.work(request.id());

        assertThat(repository.getByName(request.id())).as("not written back").isEmpty();
        assertThat(nte.counts().violations("EcologyIdentificationWorker.work.requestStillPresent")).hasSize(1);
    }

    @Test
    void close_interruptsQueuedAndRunningRequests_whichStayWaitingUnclaimed() throws InterruptedException {
        CountDownLatch inModel = new CountDownLatch(EcologyIdentificationWorker.CONCURRENT);
        CountDownLatch never = new CountDownLatch(1);
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        identification.during(() -> {
            inModel.countDown();
            try {
                never.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("The model call was interrupted.", e);
            }
        });
        List<PendingIdentification> requests = List.of(waiting(List.of(), null, null),
                waiting(List.of(), null, null), waiting(List.of(), null, null));
        requests.forEach(request -> events.publish(new IdentificationSubmitted(request.id())));
        assertThat(inModel.await(10, TimeUnit.SECONDS)).as("two requests reach the model, the third queues").isTrue();

        worker.close();

        for (PendingIdentification request : requests) {
            PendingIdentification after = repository.getByName(request.id()).orElseThrow();
            assertThat(after.status()).isEqualTo(PendingIdentification.Status.WAITING);
            assertThat(after.attemptedAt()).as("unclaimed: the sweep after the restart picks it up").isNull();
        }
        assertThat(identification.calls()).as("the queued request never reached the model")
                .isEqualTo(EcologyIdentificationWorker.CONCURRENT);
    }

    /**
     * {@code close()} interrupts the threads one at a time, so a running request may give its permit back before the
     * queued ones are interrupted. Each model call here holds {@code close()} at that point until another call comes.
     */
    @Test
    void close_startsNoQueuedRequest_whenARunningOneStopsFirst() throws InterruptedException {
        CountDownLatch inModel = new CountDownLatch(EcologyIdentificationWorker.CONCURRENT);
        CountDownLatch oneTooMany = new CountDownLatch(EcologyIdentificationWorker.CONCURRENT + 1);
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        identification.during(() -> {
            inModel.countDown();
            oneTooMany.countDown();
            new HeldInterrupt(oneTooMany).awaitInterrupt();
        });
        List<PendingIdentification> requests = IntStream.range(0, 20)
                .mapToObj(i -> waiting(List.of(), null, null))
                .toList();
        requests.forEach(request -> events.publish(new IdentificationSubmitted(request.id())));
        assertThat(inModel.await(10, TimeUnit.SECONDS)).as("two requests reach the model, the rest queue").isTrue();

        worker.close();

        assertThat(identification.calls()).as("no queued request reached the model")
                .isEqualTo(EcologyIdentificationWorker.CONCURRENT);
        assertThat(requests).allSatisfy(request -> {
            PendingIdentification after = repository.getByName(request.id()).orElseThrow();
            assertThat(after.status()).isEqualTo(PendingIdentification.Status.WAITING);
            assertThat(after.attemptedAt()).as("unclaimed: the sweep after the restart picks it up").isNull();
        });
    }

    @Test
    void submittedRequest_isWorkedInTheBackground() throws InterruptedException {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));

        PendingIdentificationId id = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                null, IdentifyRow.of(ImageUpload.of(ImageFixtures.decodableJpeg()), "the bee", null, null));

        Instant deadline = Instant.now().plusSeconds(10);
        while (repository.getByName(id).orElseThrow().waiting() && Instant.now().isBefore(deadline)) {
            Thread.sleep(20);
        }
        assertThat(repository.getByName(id).orElseThrow().status())
                .isEqualTo(PendingIdentification.Status.NOT_KEPT);
    }

    /** A {@code WAITING} request of Patrick's, its photo stored where a submit stores it; nothing is published. */
    private PendingIdentification waiting(List<Participant> searched, @Nullable ZoneId zone,
                                          @Nullable SightingId correcting) {
        FileName photo = store.store(PENDING_SPACE, ImageUpload.of(ImageFixtures.decodableJpeg()));
        PendingIdentification request = new PendingIdentification(PendingIdentificationId.create(), PATRICK,
                searched, List.of(), WHEN, zone, null, null, "On the borage.", "the bee", 3, "adult",
                "on the flower head", correcting, photo, PendingIdentification.Status.WAITING, WHEN, null, null,
                null);
        repository.insert(request);
        return request;
    }

    private PendingIdentification.Failure failure(PendingIdentificationId id) {
        PendingIdentification settled = repository.getByName(id).orElseThrow();
        assertThat(settled.status()).isEqualTo(PendingIdentification.Status.FAILED);
        return settled.failure();
    }

    private Set<SightingId> sightingsShowing(EntityRef subject) {
        Set<SightingId> ids = new HashSet<>();
        sightingRepository.getByNaturalistAndParticipants(PATRICK, Set.of(subject))
                .forEach(sighting -> ids.add(sighting.id()));
        return ids;
    }

    private static IdentificationOutcome.Received received(EntityRef landing) {
        return new IdentificationOutcome.Received(landing, null, Boolean.TRUE, IDENTIFICATION);
    }

    /** The model's answer: only what a reply not kept hands on is filled. */
    private static ProposedAnswer paintedLady() {
        return new ProposedAnswer(
                new EolProposedLineage("Animalia", "Insecta", "Lepidoptera", "Nymphalidae", "Vanessa",
                        "Vanessa cardui"),
                "SPECIES", "painted lady", 0.9, "orange wings with black and white tips",
                List.of(), null, null, Map.of());
    }

    /** EOL placed it in Insecta, through Animalia and Arthropoda. */
    private static EolPlacement placement() {
        List<EolTaxon> taxa = List.of(taxon(1, "Animalia"), taxon(2, "Arthropoda"), taxon(3, "Insecta"));
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static EolTaxon taxon(int id, String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName,
                canonicalName, null, null, EolPageId.of("1"), null, new EolProvenance("dh", "test", null));
    }

    /** A catalogue that throws {@link #failure} from every slug lookup while it is set. */
    /**
     * A model call that fails when interrupted, and keeps the interrupting thread waiting meanwhile: the JDK closes the
     * channel a thread is blocked on from within {@link Thread#interrupt()}.
     */
    private static final class HeldInterrupt extends AbstractInterruptibleChannel {

        private final CountDownLatch interrupted = new CountDownLatch(1);

        private final CountDownLatch anotherCall;

        private HeldInterrupt(CountDownLatch anotherCall) {
            this.anotherCall = anotherCall;
        }

        private void awaitInterrupt() {
            begin();
            try {
                interrupted.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            try {
                end(false);
            } catch (AsynchronousCloseException e) {
                throw new IllegalStateException("The model call was interrupted.", e);
            }
        }

        @Override
        protected void implCloseChannel() {
            interrupted.countDown();
            try {
                anotherCall.await(300, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static final class FailingCatalog implements Catalog {
        private final Catalog delegate;
        @Nullable
        RuntimeException failure;

        FailingCatalog(Catalog delegate) {
            this.delegate = delegate;
        }

        @Override
        public SearchResults search(String text) {
            return delegate.search(text);
        }

        @Override
        public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
            return delegate.domainsReferencing(referenceType);
        }

        @Override
        public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
            return delegate.findReferencesTo(target);
        }

        @Override
        public Optional<EntityRef> findBySlug(String slug) {
            if (failure != null) {
                throw failure;
            }
            return delegate.findBySlug(slug);
        }
    }

    /** Bytes that are no photo never reach the model. */
    @Test
    void storedPhotoThatIsNoPhoto_failsPhotoUnusableWithoutAskingTheModel() throws IOException {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE));
        PendingIdentification request = waiting(List.of(), null, null);
        Files.writeString(store.files().stream()
                .filter(file -> file.getFileName().toString().equals(NamedValues.value(request.photo())))
                .findFirst().orElseThrow(), "not a photo");

        worker.work(request.id());

        assertThat(failure(request.id()).reason()).isEqualTo(PendingIdentification.Failure.Reason.PHOTO_UNUSABLE);
        assertThat(identification.calls()).isZero();
        assertThat(nte.counts().violationsUnder("EcologyIdentificationWorker.work.upload")).isNotEmpty();
    }
}
