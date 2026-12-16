package com.naturalist.ecology.journal;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.Visibility;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
    @Wired
    PhotoQuery photoQuery;

    @Test
    void recordIdentified_received_participantPhotoAndIdentificationSaved() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, "Routed by its class."));

        IdentifiedSighting answer = command.recordIdentified(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)), List.of(), WHEN,
                TestZoneIdentifiers.Zone.Backyard.id, null, null, "On the borage.", row(3, "adult"));

        IdentifiedSighting.Recorded recorded = (IdentifiedSighting.Recorded) answer;
        assertThat(recorded.identified()).isEqualTo(EcologyFixtureRefs.HONEY_BEE);
        assertThat(recorded.routingNote()).isEqualTo("Routed by its class.");
        assertThat(identification.calls()).isEqualTo(1);
        Sighting stored = query.sightings().getByName(recorded.id()).orElseThrow();
        assertThat(stored.participants()).containsExactly(
                new Participant(EcologyFixtureRefs.BORAGE, null, null),
                new Participant(EcologyFixtureRefs.HONEY_BEE, 3, "adult"));
        assertThat(stored.identification()).isEqualTo(IDENTIFICATION);
        assertThat(stored.notes()).isEqualTo("On the borage.");
        List<SightingPhoto> photos = query.photos().forSightings(Set.of(recorded.id())).stream().toList();
        assertThat(photos).hasSize(1);
        assertThat(photos.getFirst().shows()).containsExactly(EcologyFixtureRefs.HONEY_BEE);
        Photo kept = photoQuery.byId(photos.getFirst().photo()).orElseThrow();
        assertThat(kept.owner()).isEqualTo(PATRICK);
        assertThat(kept.visibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, kept.file())).isPresent();
    }

    @Test
    void recordIdentified_notKept_nothingSaved() {
        int before = sightingCount();
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                row(null, null));

        assertThat(answer).isEqualTo(new IdentifiedSighting.NotKept("NOT_FOUND", null, null, "I see only a leaf.",
                null, null, null));
        assertThat(sightingCount()).isEqualTo(before);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void recordIdentified_area_storedOnTheSighting() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));
        GridCell area = GridCell.of(1092, -2945);

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, area,
                null, row(null, null));

        Sighting stored = query.sightings().getByName(((IdentifiedSighting.Recorded) answer).id()).orElseThrow();
        assertThat(stored.area()).as("the sighting's own area").isEqualTo(area);
        assertThat(identification.lastArea()).as("the model is not handed the sighting's area, only the row's").isNull();
    }

    @Test
    void recordIdentified_locationAndWhen_reachTheModelOnly() {
        identification.answer(new IdentificationOutcome.Received(EcologyFixtureRefs.HONEY_BEE, null, Boolean.FALSE,
                IDENTIFICATION));
        GridCell area = GridCell.of(1092, -2945);

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                new IdentifyRow(ImageUpload.of(ImageFixtures.decodableJpeg()), "the bee", null, null,
                        "backyard, Redding CA", area));

        assertThat(identification.lastMetadata()).isEqualTo(new ImageMetadata("backyard, Redding CA", WHEN));
        assertThat(identification.lastArea()).isEqualTo(area);
        IdentifiedSighting.Recorded recorded = (IdentifiedSighting.Recorded) answer;
        assertThat(recorded.checkedAgainstEol()).as("EOL could not check the answer").isFalse();
        assertThat(query.sightings().getByName(recorded.id()).orElseThrow().area())
                .as("the row's area is the model's hint; the sighting's own area is a separate argument").isNull();
    }

    @Test
    void recordIdentified_notKept_carriesTheAnswersEvidenceAndEolLineage() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                paintedLady(), placement(), null, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                row(null, null));

        assertThat(answer).isEqualTo(new IdentifiedSighting.NotKept("NO_RECEIVER", "Vanessa cardui",
                "painted lady", null, null, "orange wings with black and white tips",
                List.of("Animalia", "Arthropoda", "Insecta")));
    }

    @Test
    void recordIdentified_notKeptUnplaced_hasNoEolLineage() {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NO_RECEIVER,
                paintedLady(), null, null, null));

        IdentifiedSighting.NotKept answer = (IdentifiedSighting.NotKept) command.recordIdentified(PATRICK, List.of(),
                List.of(), WHEN, null, null, null, null, row(null, null));

        assertThat(answer.eolLineage()).isNull();
        assertThat(answer.evidence()).isEqualTo("orange wings with black and white tips");
    }

    @Test
    void recordIdentified_invalidSearchRow_neverIdentifies() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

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
                WHEN, null, null, null, null, row(5, "adult"));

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

        assertThatThrownBy(() -> command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
                row(null, null)))
                .isSameAs(refused);

        assertThat(sightingCount()).isEqualTo(before);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void recordIdentified_onlyTheIdentifyRow_isEnough() {
        identification.answer(received(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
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
                null, Boolean.TRUE));
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        assertThat(stored.notes()).isEqualTo("A swallowtail came too.");
        assertThat(stored.participants())
                .extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE,
                        EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
        assertThat(stored.identification()).isEqualTo(IDENTIFICATION);
        assertThat(query.photos().forSightings(Set.of(id)).stream()
                .filter(photo -> photoQuery.byId(photo.photo())
                        .map(kept -> store.stored.contains(kept.file())).orElse(false))
                .toList())
                .singleElement()
                .satisfies(photo -> assertThat(photo.shows())
                        .containsExactly(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL));
    }

    @Test
    void correctIdentified_alreadyIdentified_refusedWithoutCall() {
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));
        SightingId id = ((IdentifiedSighting.Recorded) command.recordIdentified(PATRICK, List.of(), List.of(), WHEN,
                null, null, null, null, row(null, null))).id();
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
    void correctIdentified_droppingTheSubjectOfASubmittedShare_refusedWithoutCall() {
        SightingId id = TestEcologyIdentifiers.Sightings.EggLaying.id;
        Sighting before = query.sightings().getByName(id).orElseThrow();
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

        assertThatThrownBy(() -> command.correctIdentified(PATRICK, id, stored -> stored
                        .withInteractions(List.of())
                        .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))),
                row(null, null)))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(identification.calls()).isZero();
        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentified.shareSubjectKept"))
                .hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void recordIdentified_photoNotStored_sightingStays() {
        store.storeFailure = new UncheckedIOException(new IOException("The disk is full."));
        identification.answer(received(EcologyFixtureRefs.HONEY_BEE, null));

        IdentifiedSighting answer = command.recordIdentified(PATRICK, List.of(), List.of(), WHEN, null, null, null, null,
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
                null, null, null, null, row(null, null))).id();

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

    /** The model's answer: only what a reply not kept hands on is filled. */
    private static ProposedAnswer paintedLady() {
        return new ProposedAnswer(
                new EolProposedLineage("Animalia", "Insecta", "Lepidoptera", "Nymphalidae", "Vanessa",
                        "Vanessa cardui"),
                "SPECIES", "painted lady",
                new Description("A butterfly.", "An orange butterfly.", "A migratory nymphalid.",
                        "Vanessa cardui, a cosmopolitan nymphalid."),
                List.of(), 0.9, "orange wings with black and white tips",
                List.of(), null, null, null, Map.of());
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

    private static IdentifyRow row(Integer count, String stage) {
        return IdentifyRow.of(ImageUpload.of(ImageFixtures.decodableJpeg()), "the insect on the flower", count,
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
