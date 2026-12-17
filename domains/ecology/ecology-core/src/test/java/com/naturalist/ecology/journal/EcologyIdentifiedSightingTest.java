package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A sighting submitted with one participant to be identified from a photo: the request is saved and queued, and no
 * model is asked on submit.
 */
class EcologyIdentifiedSightingTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");
    private static final String PENDING_SPACE = "identification-pending";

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
    JournalCommand.SightingCommand command;
    @Wired
    JournalQuery query;
    @Wired
    JournalRepository.SightingRepository sightingRepository;

    @Test
    void recordIdentifiedSavesAWaitingRequestAndCallsNoModel() {
        List<IdentificationSubmitted> published = new ArrayList<>();
        events.subscribe(IdentificationSubmitted.class, published::add);
        int sightingsBefore = sightingCount();

        PendingIdentificationId id = command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)), List.of(), WHEN,
                TestZoneIdentifiers.Zone.Backyard.id, null, null, "On the borage.", row(3, "adult"));

        assertThat(identification.calls()).as("no model is asked on submit").isZero();
        PendingIdentification saved = query.identifications().forNaturalistAndId(PATRICK, id).orElseThrow();
        assertThat(saved.status()).isEqualTo(PendingIdentification.Status.WAITING);
        assertThat(saved.attemptedAt()).isNull();
        assertThat(saved.searched()).containsExactly(new Participant(EcologyFixtureRefs.BORAGE, null, null));
        assertThat(saved.observedOn()).isEqualTo(WHEN);
        assertThat(saved.zone()).isEqualTo(TestZoneIdentifiers.Zone.Backyard.id);
        assertThat(saved.notes()).isEqualTo("On the borage.");
        assertThat(saved.target()).isEqualTo("the insect on the flower");
        assertThat(saved.count()).isEqualTo(3);
        assertThat(saved.stage()).isEqualTo("adult");
        assertThat(saved.correcting()).isNull();
        assertThat(saved.photo()).isNotNull();
        assertThat(store.read(PENDING_SPACE, saved.photo())).as("the photo waits in its own space").isPresent();
        assertThat(published).containsExactly(new IdentificationSubmitted(id));
        assertThat(sightingCount()).as("no sighting is written until the model answers").isEqualTo(sightingsBefore);
    }

    @Test
    void recordIdentified_areaFromThePhotoWhenNoneIsGiven() {
        byte[] located = ImageFixtures.decodableJpeg(ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null,
                ImageFixtures.PORTLAND.latitude(), ImageFixtures.PORTLAND.longitude()));

        PendingIdentificationId id = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                null, IdentifyRow.of(ImageUpload.of(located), "the bee", null, null));

        PendingIdentification saved = query.identifications().forNaturalistAndId(PATRICK, id).orElseThrow();
        assertThat(saved.area()).as("read from the photo before its metadata is stripped")
                .isEqualTo(GridCell.of(ImageFixtures.PORTLAND));
    }

    @Test
    void recordIdentified_givenAreaIsKept() {
        GridCell area = GridCell.of(1092, -2945);

        PendingIdentificationId id = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, area,
                null, row(null, null));

        assertThat(query.identifications().forNaturalistAndId(PATRICK, id).orElseThrow().area()).isEqualTo(area);
    }

    @Test
    void fourthWaitingIsRefused() {
        // Patrick's fixtures hold one waiting request: two more make three
        command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null, row(null, null));
        command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null, row(null, null));
        List<?> storedBefore = List.copyOf(store.stored);

        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                row(null, null)))
                .isInstanceOf(TooManyPendingIdentificationsException.class);

        assertThat(store.stored).as("nothing is stored for a refused submit").isEqualTo(storedBefore);
        assertThat(nte.counts().violations("EcologySightingCommandImpl.recordIdentified.fewerThanMaxWaiting"))
                .hasSize(1);
        assertThat(query.identifications().forNaturalist(PATRICK, PageRequest.console(0)).stream()
                .filter(PendingIdentification::waiting).count()).isEqualTo(3);
        // Patrick's three do not count against another naturalist
        PendingIdentificationId delias = command.recordIdentified(DELIA, List.of(), List.of(), WHEN, null, null,
                null, null, row(null, null));
        assertThat(query.identifications().forNaturalistAndId(DELIA, delias)).isPresent();
    }

    @Test
    void recordIdentified_invalidForm_storesNothing() {
        assertThatThrownBy(() -> command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)), List.of(), WHEN, null, null,
                null, null, row(null, null)))
                .isInstanceOf(UnknownParticipantException.class);
        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN,
                TestZoneIdentifiers.Zone.NotFound.id, null, null, null, row(null, null)))
                .isInstanceOf(UnknownZoneException.class);
        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), null, null, null, null, null,
                row(null, null)))
                .isInstanceOf(InvariantViolationException.class);
        // an interaction may not name the participant still to be identified
        assertThatThrownBy(() -> command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE, InteractionKind.NECTAR_FROM,
                        EcologyFixtureRefs.BORAGE)),
                WHEN, null, null, null, null, row(null, null)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(store.stored).isEmpty();
        assertThat(nte.counts().violations("EcologySightingCommandImpl.recordIdentified.participantsCatalogued"))
                .hasSize(1);
        assertThat(nte.counts().violations(
                "EcologySightingCommandImpl.recordIdentified.interactionEndsAreParticipants")).hasSize(1);
        assertThat(waitingCount(PATRICK)).isEqualTo(1);
    }

    @Test
    void recordIdentified_unusablePhoto_isRefusedAndStoresNothing() {
        // a PNG whose header reads but whose body does not decode: the store refuses it, which the consoles answer 422
        IdentifyRow undecodable = IdentifyRow.of(ImageUpload.of(ImageFixtures.corruptBodyPng()), "the bee", null,
                null);

        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                undecodable))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(store.stored).isEmpty();
        assertThat(waitingCount(PATRICK)).isEqualTo(1);
    }

    @Test
    void correctIdentified_savesTheCorrectedSightingAsARequest() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting before = query.sightings().getByName(id).orElseThrow();

        PendingIdentificationId pending = command.correctIdentified(PATRICK, id,
                stored -> stored.withNotes("A swallowtail came too."), row(1, null));

        PendingIdentification saved = query.identifications().forNaturalistAndId(PATRICK, pending).orElseThrow();
        assertThat(saved.correcting()).isEqualTo(id);
        assertThat(saved.notes()).isEqualTo("A swallowtail came too.");
        assertThat(saved.searched()).isEqualTo(before.participants());
        assertThat(saved.interactions()).isEqualTo(before.interactions());
        assertThat(saved.observedOn()).isEqualTo(before.observedOn());
        assertThat(saved.zone()).isEqualTo(before.zone());
        assertThat(saved.status()).isEqualTo(PendingIdentification.Status.WAITING);
        assertThat(query.sightings().getByName(id).orElseThrow()).as("the sighting waits for the answer")
                .isEqualTo(before);
        assertThat(identification.calls()).isZero();
    }

    @Test
    void correctIdentifiedRefusesAnIdentifiedSighting() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        sightingRepository.update(query.sightings().getByName(id).orElseThrow()
                .withIdentification(new Identification(0.9, "Banded abdomen.", List.of())));

        assertThatThrownBy(() -> command.correctIdentified(PATRICK, id,
                stored -> stored.withNotes("A second look."), row(null, null)))
                .isInstanceOf(AlreadyIdentifiedException.class);

        assertThat(store.stored).isEmpty();
        assertThat(waitingCount(PATRICK)).isEqualTo(1);
    }

    @Test
    void correctIdentified_droppingTheSubjectOfASubmittedShare_isRefused() {
        SightingId id = TestEcologyIdentifiers.Sightings.EggLaying.id;

        assertThatThrownBy(() -> command.correctIdentified(PATRICK, id, stored -> stored
                        .withInteractions(List.of())
                        .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))),
                row(null, null)))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentified.shareSubjectKept"))
                .hasSize(1);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void correctIdentified_anotherNaturalistsSighting_isNotFound() {
        assertThatThrownBy(() -> command.correctIdentified(DELIA, TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                stored -> stored, row(null, null)))
                .isInstanceOf(EntryNotFoundException.class);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void correct_ofASightingWhoseIdentifiedRankTheCatalogueDoesNotKnow_succeeds() {
        // a rank the receiver wrote after the catalogue was built: the catalogue does not know it yet
        SightingId id = SightingId.create();
        sightingRepository.insert(new Sighting(id, PATRICK,
                List.of(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)), List.of(), WHEN, null, null,
                null, null, new Identification(0.9, "Three leaflets.", List.of())));

        command.correct(PATRICK, id, stored -> stored.withNotes("Clover in the lawn."));

        assertThat(query.sightings().getByName(id).orElseThrow().notes()).isEqualTo("Clover in the lawn.");
    }

    @Test
    void correct_addingAParticipantTheCatalogueDoesNotKnow_isRefused() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting before = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> stored.withParticipants(List.of(
                stored.participants().getFirst(), stored.participants().get(1),
                new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)))))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(before);
    }

    private static IdentifyRow row(Integer count, String stage) {
        return IdentifyRow.of(ImageUpload.of(ImageFixtures.decodableJpeg()), "the insect on the flower", count,
                stage);
    }

    private int sightingCount() {
        return query.sightings().forNaturalist(PATRICK, PageRequest.console(0)).content().size();
    }

    private long waitingCount(NaturalistName naturalist) {
        return query.identifications().forNaturalist(naturalist, PageRequest.console(0)).stream()
                .filter(PendingIdentification::waiting).count();
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-identified-sighting");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
