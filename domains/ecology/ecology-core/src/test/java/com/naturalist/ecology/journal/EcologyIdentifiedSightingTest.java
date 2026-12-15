package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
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
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A sighting recorded or corrected with one participant identified from a photo. */
class EcologyIdentifiedSightingTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");
    private static final Identification IDENTIFICATION =
            new Identification(0.9, "Banded abdomen and pollen baskets.", List.of());

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    EcologyRecordingImageStore store = new EcologyRecordingImageStore(
            new FilesystemImageStore(newImageRoot(), Resilience.noOp()));
    @Fake
    ImageStore imageStore = store;
    EcologyScriptedIdentificationCommand identification = new EcologyScriptedIdentificationCommand();
    @Fake
    IdentificationCommand identificationCommand = identification;
    @Wired
    JournalCommand.SightingCommand command;
    @Wired
    JournalQuery query;

    @Test
    void recordIdentified_received_participantPhotoAndIdentificationSaved() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, "Routed by its class."));

        IdentifiedSighting answer = command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)), List.of(), WHEN,
                TestZoneIdentifiers.Zone.Backyard.id, null, "On the borage.", row(3, "adult"));

        IdentifiedSighting.Recorded recorded = (IdentifiedSighting.Recorded) answer;
        assertThat(recorded.identified()).isEqualTo(EcologyFixtureRefs.HONEY_BEE);
        assertThat(recorded.routingNote()).isEqualTo("Routed by its class.");
        assertThat(identification.calls()).isEqualTo(1);
        assertThat(identification.lastKeep()).isEqualTo(IdentificationCommand.Keep.NAME_ONLY);
        Sighting stored = query.sightings().getByName(recorded.id()).orElseThrow();
        assertThat(stored.participants()).containsExactly(
                new Participant(EcologyFixtureRefs.BORAGE, null, null),
                new Participant(EcologyFixtureRefs.HONEY_BEE, 3, "adult"));
        assertThat(stored.identification()).isEqualTo(IDENTIFICATION);
        assertThat(stored.notes()).isEqualTo("On the borage.");
        List<SightingPhoto> photos = query.photos().forSightings(Set.of(recorded.id())).stream().toList();
        assertThat(photos).hasSize(1);
        assertThat(photos.getFirst().shows()).containsExactly(EcologyFixtureRefs.HONEY_BEE);
        assertThat(store.read(JournalSettings.IMAGE_SPACE, photos.getFirst().resourceName())).isPresent();
    }

    @Test
    void recordIdentified_notKept_nothingSaved() {
        int before = sightingCount();
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                row(null, null));

        assertThat(answer).isEqualTo(new IdentifiedSighting.NotKept("NOT_FOUND", null, null, "I see only a leaf.",
                null));
        assertThat(sightingCount()).isEqualTo(before);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void recordIdentified_invalidSearchRow_neverIdentifies() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

        assertThatThrownBy(() -> command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)), List.of(), WHEN, null, null,
                null, row(null, null)))
                .isInstanceOf(UnknownParticipantException.class);
        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN,
                TestZoneIdentifiers.Zone.NotFound.id, null, null, row(null, null)))
                .isInstanceOf(UnknownZoneException.class);
        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), null, null, null, null,
                row(null, null)))
                .isInstanceOf(InvariantViolationException.class);
        // an interaction may not name the participant still to be identified
        assertThatThrownBy(() -> command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE, InteractionKind.NECTAR_FROM,
                        EcologyFixtureRefs.BORAGE)),
                WHEN, null, null, null, row(null, null)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(identification.calls()).isZero();
        assertThat(nte.counts().violations("EcologySightingCommandImpl.recordIdentified.participantsCatalogued"))
                .hasSize(1);
        assertThat(nte.counts().violations(
                "EcologySightingCommandImpl.recordIdentified.interactionEndsAreParticipants")).hasSize(1);
    }

    @Test
    void recordIdentified_sameAsSearchRow_mergesIntoOne() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, 2, null),
                        new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE, InteractionKind.NECTAR_FROM,
                        EcologyFixtureRefs.BORAGE)),
                WHEN, null, null, null, row(5, "adult"));

        Sighting stored = query.sightings().getByName(((IdentifiedSighting.Recorded) answer).id()).orElseThrow();
        assertThat(stored.participants()).containsExactly(
                new Participant(EcologyFixtureRefs.HONEY_BEE, 2, "adult"),
                new Participant(EcologyFixtureRefs.BORAGE, null, null));
        assertThat(stored.interactions()).hasSize(1);
    }

    @Test
    void recordIdentified_refused_propagatesNothingSaved() {
        int before = sightingCount();
        IdentificationRefused refused = new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED,
                "DAILY", null);
        identification.refuse(refused);

        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                row(null, null)))
                .isSameAs(refused);

        assertThat(sightingCount()).isEqualTo(before);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void recordIdentified_onlyTheIdentifyRow_isEnough() {
        identification.answer(received(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                row(null, "larva"));

        SightingId id = ((IdentifiedSighting.Recorded) answer).id();
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        assertThat(stored.participants()).containsExactly(
                new Participant(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, null, "larva"));
        assertThat(query.photos().forSightings(Set.of(id)).stream().toList())
                .singleElement()
                .satisfies(photo -> assertThat(photo.shows())
                        .containsExactly(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL));
    }

    @Test
    void correctIdentified_addsTheIdentifiedParticipant() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        identification.answer(received(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, null));

        IdentifiedSighting answer = command.correctIdentified(PATRICK, id,
                stored -> stored.withNotes("A swallowtail came too."), row(1, null));

        assertThat(answer).isEqualTo(new IdentifiedSighting.Recorded(id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                null));
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        assertThat(stored.notes()).isEqualTo("A swallowtail came too.");
        assertThat(stored.participants())
                .extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE,
                        EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
        assertThat(stored.identification()).isEqualTo(IDENTIFICATION);
        assertThat(query.photos().forSightings(Set.of(id)).stream()
                .filter(photo -> store.stored.contains(photo.resourceName()))
                .toList())
                .singleElement()
                .satisfies(photo -> assertThat(photo.shows())
                        .containsExactly(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL));
    }

    @Test
    void correctIdentified_alreadyIdentified_refusedWithoutCall() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));
        SightingId id = ((IdentifiedSighting.Recorded) command.recordIdentified(PATRICK, List.of(), List.of(), WHEN,
                null, null, null, row(null, null))).id();
        Sighting before = query.sightings().getByName(id).orElseThrow();
        int calls = identification.calls();
        identification.answer(received(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, null));

        assertThatThrownBy(() -> command.correctIdentified(PATRICK, id,
                stored -> stored.withNotes("A second look."), row(null, null)))
                .isInstanceOf(AlreadyIdentifiedException.class);

        assertThat(identification.calls()).isEqualTo(calls);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void recordIdentified_photoNotStored_sightingStays() {
        store.storeFailure = new UncheckedIOException(new IOException("The disk is full."));
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null,
                row(null, null));

        SightingId id = ((IdentifiedSighting.Recorded) answer).id();
        assertThat(query.sightings().getByName(id).orElseThrow().participants())
                .extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.HONEY_BEE);
        assertThat(query.photos().forSightings(Set.of(id)).stream().toList()).isEmpty();
        assertThat(identification.calls()).isEqualTo(1);
    }

    @Test
    void correct_ofASightingWhoseIdentifiedRankTheCatalogueDoesNotKnow_succeeds() {
        // a rank the receiver wrote after the catalogue was built: the catalogue does not know it yet
        identification.answer(received(EcologyFixtureRefs.WHITE_CLOVER, null));
        SightingId id = ((IdentifiedSighting.Recorded) command.recordIdentified(PATRICK, List.of(), List.of(), WHEN,
                null, null, null, row(null, null))).id();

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

    private static IdentificationOutcome.Received received(EntityRef landing,
                                                           String routingNote) {
        return new IdentificationOutcome.Received(landing, routingNote, Boolean.TRUE, IDENTIFICATION);
    }

    private static IdentifyRow row(Integer count, String stage) {
        return new IdentifyRow(ImageUpload.of(ImageFixtures.decodableJpeg()), "the insect on the flower", count,
                stage);
    }

    private int sightingCount() {
        return query.sightings().forNaturalist(PATRICK, PageRequest.console(0)).content().size();
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-identified-sighting");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
