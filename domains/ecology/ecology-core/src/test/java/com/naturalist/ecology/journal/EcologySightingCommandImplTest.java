package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.Visibility;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneCommand;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologySightingCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    @Fake(ImageStore.class)
    ImageStoreMock store = new ImageStoreMock();
    @Wired
    JournalCommand.SightingCommand command;
    @Wired
    JournalQuery query;
    @Wired
    ZoneCommand zoneCommand;
    @Wired
    PhotoQuery photoQuery;
    @Wired
    PhotoCommand photoStore;
    @Wired
    PhotoReviewCommand reviewCommand;
    @Wired
    EcologyRecordingSharedPhotoReceivers receivers;

    @Test
    void record_storesTheSightingForTheNaturalist() {
        SightingId id = command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, 2, null),
                        new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE, InteractionKind.NECTAR_FROM,
                        EcologyFixtureRefs.BORAGE)),
                WHEN, TestZoneIdentifiers.Zone.Backyard.id, SubZoneName.of("backyard-north"), "  ");

        Sighting stored = query.sightings().getByName(id).orElseThrow();
        assertThat(stored.observedBy()).isEqualTo(PATRICK);
        assertThat(stored.participants()).hasSize(2);
        assertThat(stored.interactions()).hasSize(1);
        assertThat(stored.zone()).isEqualTo(TestZoneIdentifiers.Zone.Backyard.id);
        assertThat(stored.subZone()).isEqualTo(SubZoneName.of("backyard-north"));
        assertThat(stored.notes()).isNull();
    }

    @Test
    void record_uncataloguedParticipant_isRefusedCountedAndStoresNothing() {
        long before = query.sightings().forNaturalist(PATRICK, PageRequest.console(0))
                .content().size();

        assertThatThrownBy(() -> command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)),
                List.of(), WHEN, null, null, null))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.record.participantsCatalogued"))
                .hasSize(1);
        assertThat(query.sightings().forNaturalist(PATRICK, PageRequest.console(0))
                .content().size()).isEqualTo((int) before);
    }

    @Test
    void record_unknownZone_isRefusedCountedAndStoresNothing() {
        assertThatThrownBy(() -> command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)),
                List.of(), WHEN, TestZoneIdentifiers.Zone.NotFound.id, null, null))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_subZoneOutsideItsZone_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)),
                List.of(), WHEN, TestZoneIdentifiers.Zone.Box1.id, SubZoneName.of("backyard-north"), null))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.record.subZoneInZone")).hasSize(1);
    }

    @Test
    void correct_changesTheStoredSighting() {
        Sighting original = query.sightings()
                .getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id).orElseThrow();

        command.correct(PATRICK, original.withNotes("Four bees, not three."));

        assertThat(query.sightings().getByName(original.id()).orElseThrow().notes())
                .isEqualTo("Four bees, not three.");
    }

    @Test
    void correct_byAnotherNaturalist_isRefusedCountedAndChangesNothing() {
        Sighting original = query.sightings()
                .getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id).orElseThrow();

        assertThatThrownBy(() -> command.correct(DELIA, original.withNotes("Not yours.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(query.sightings().getByName(original.id()).orElseThrow()).isEqualTo(original);
    }

    @Test
    void correct_missingId_isRefusedAndCounted() {
        Sighting ghost = query.sightings()
                .getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id).orElseThrow();
        Sighting missing = new Sighting(TestEcologyIdentifiers.NotFound.sighting, PATRICK, ghost.participants(),
                ghost.interactions(), ghost.observedOn(), null, null, null, null, null);

        assertThatThrownBy(() -> command.correct(PATRICK, missing))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void correct_changingTheOwner_isRefusedAsNotFound() {
        Sighting original = query.sightings()
                .getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id).orElseThrow();
        Sighting handedOver = new Sighting(original.id(), DELIA, original.participants(), original.interactions(),
                original.observedOn(), original.zone(), original.subZone(), original.area(), original.notes(),
                original.identification());

        assertThatThrownBy(() -> command.correct(PATRICK, handedOver))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.ownerUnchanged")).hasSize(1);
        assertThat(query.sightings().getByName(original.id()).orElseThrow().observedBy()).isEqualTo(PATRICK);
    }

    @Test
    void delete_byAnotherNaturalist_isRefusedCountedAndDeletesNothing() {
        assertThatThrownBy(() -> command.delete(DELIA, TestEcologyIdentifiers.Sightings.PipevineLarvae.id))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.delete.ownedByViewer")).hasSize(1);
        assertThat(query.sightings().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id)).isPresent();
        assertThat(store.deleted()).isEmpty();
    }

    @Test
    void delete_missingId_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.delete(PATRICK, TestEcologyIdentifiers.NotFound.sighting))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.delete.entryFound")).hasSize(1);
    }

    @Test
    void delete_withTwoPhotos_deletesBothRows_thenReleasesBothPhotos() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        List<SightingPhoto> photos = query.photos().forSightings(Set.of(id)).stream().toList();
        assertThat(photos).hasSize(2);
        Set<PhotoId> stored = photos.stream().map(SightingPhoto::photo).collect(Collectors.toSet());
        List<FileName> files = photoQuery.byIds(stored).stream().map(Photo::file).toList();
        assertThat(files).hasSize(2);

        command.delete(PATRICK, id);

        assertThat(query.sightings().getByName(id)).isEmpty();
        assertThat(query.photos().forSightings(Set.of(id)).size()).isZero();
        assertThat(photoQuery.byIds(stored).size()).isZero();
        assertThat(store.deleted()).containsExactlyInAnyOrderElementsOf(files);
    }

    @Test
    void delete_withAStoredPhotoThatBreaksItsRules_stillDeletes_andReleasesTheOthers() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Set<PhotoId> stored = query.photos().forSightings(Set.of(id)).stream()
                .map(SightingPhoto::photo).collect(Collectors.toSet());
        PhotoId notVersion7 = PhotoId.of(UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479"));

        commandAlsoReading(new SightingPhoto(SightingPhotoId.create(), id, WHEN, notVersion7, List.of(), null))
                .delete(PATRICK, id);

        assertThat(query.sightings().getByName(id)).isEmpty();
        assertThat(query.photos().forSightings(Set.of(id)).size()).isZero();
        assertThat(photoQuery.byIds(stored).size()).isZero();
        assertThat(nte.counts().violations("EcologySightingCommandImpl.delete.photo.photo")).hasSize(1);
    }

    /**
     * A shared photo is on its organism's public page, which refers to the same stored photo: deleting its sighting
     * removes the journal rows but keeps that photo stored and public. The sighting's private photo is released.
     */
    @Test
    void deleteSighting_sharedPhotoStaysPublic() {
        SightingId id = TestEcologyIdentifiers.Sightings.EggLaying.id;
        SightingPhoto submitted = query.photos()
                .getByName(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id).orElseThrow();
        SightingPhoto privately = query.photos()
                .getByName(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Fourth.id).orElseThrow();
        reviewCommand.approve(submitted.id());

        command.delete(PATRICK, id);

        assertThat(query.photos().forSightings(Set.of(id)).size()).isZero();
        assertThat(photoQuery.byId(submitted.photo())).get().extracting(Photo::visibility)
                .isEqualTo(Visibility.PUBLIC);
        assertThat(photoQuery.byId(privately.photo())).isEmpty();
    }

    @Test
    void delete_linkedByAStory_leavesTheStoryWithThatLinkRemoved() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        assertThat(query.stories().getByName(TestEcologyIdentifiers.Stories.PipevineWeek.id).orElseThrow()
                .sightings()).contains(id);

        command.delete(PATRICK, id);

        Story week = query.stories().getByName(TestEcologyIdentifiers.Stories.PipevineWeek.id).orElseThrow();
        assertThat(week.sightings()).containsExactly(TestEcologyIdentifiers.Sightings.EggLaying.id);
    }

    @Test
    void correct_droppingATaggedParticipant_removesItFromThePhotosTags() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhotoId tagged = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        assertThat(query.photos().getByName(tagged).orElseThrow().shows())
                .containsExactly(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);

        command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))));

        assertThat(query.photos().getByName(tagged).orElseThrow().shows()).isEmpty();
        assertThat(query.sightings().getByName(id).orElseThrow().participants()).hasSize(1);
    }

    @Test
    void correct_droppingTheSubjectOfASubmittedShare_isRefusedAndWritesNothing() {
        SightingId id = TestEcologyIdentifiers.Sightings.EggLaying.id;
        Sighting before = query.sightings().getByName(id).orElseThrow();
        SightingPhoto photo = query.photos().getByName(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id)
                .orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null)))))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.shareSubjectKept")).hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(before);
        assertThat(query.photos().getByName(photo.id()).orElseThrow()).isEqualTo(photo);
    }

    @Test
    void correct_droppingTheSubjectOfASharedShare_isRefused() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhotoId photoId = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        JournalRepository.SightingPhotoRepository photos = nte.get(JournalRepository.SightingPhotoRepository.class);
        photos.update(photos.getByName(photoId).orElseThrow().withShare(new PhotoShare(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.SHARED, Instant.parse("2026-04-05T09:00:00Z"),
                Instant.parse("2026-04-06T09:00:00Z"), null)));
        Sighting before = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null)))))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(before);
        assertThat(query.photos().getByName(photoId).orElseThrow().shows())
                .containsExactly(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
    }

    @Test
    void correct_droppingTheSubjectOfAReturnedShare_clearsTheShareWithTheTag() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhotoId photoId = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        JournalRepository.SightingPhotoRepository photos = nte.get(JournalRepository.SightingPhotoRepository.class);
        photos.update(photos.getByName(photoId).orElseThrow().withShare(new PhotoShare(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.RETURNED, Instant.parse("2026-04-05T09:00:00Z"),
                Instant.parse("2026-04-06T09:00:00Z"), "Out of focus.")));

        command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))));

        SightingPhoto pruned = query.photos().getByName(photoId).orElseThrow();
        assertThat(pruned.shows()).isEmpty();
        assertThat(pruned.share()).isNull();
        assertThat(query.sightings().getByName(id).orElseThrow().participants()).hasSize(1);
    }

    @Test
    void correct_toOneParticipant_doesNotTagUntaggedPhotos() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhotoId untagged = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id;

        command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))));

        assertThat(query.photos().getByName(untagged).orElseThrow().shows()).isEmpty();
    }

    @Test
    void correct_withAnInvalidStoredPhoto_leavesItCountsItAndStillCorrects() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto broken = new SightingPhoto(SightingPhotoId.create(), id, WHEN, PhotoId.create(),
                List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL), null);

        commandAlsoReading(broken).correct(PATRICK, id, sighting -> sighting
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, null, null))));

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.photo.showsDistinct")).hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow().participants()).hasSize(1);
        assertThat(query.photos().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id)
                .orElseThrow().shows()).isEmpty();
    }

    /** The sighting command over a photo repository that also reads {@code broken}, a row no fixture may hold. */
    private EcologySightingCommandImpl commandAlsoReading(SightingPhoto broken) {
        return new EcologySightingCommandImpl(
                nte.get(JournalRepository.SightingRepository.class),
                alsoReading(nte.get(JournalRepository.SightingPhotoRepository.class), broken),
                nte.get(EcologyCorrectSightingTransaction.class), nte.get(EcologyDeleteSightingTransaction.class),
                nte.get(EcologyParticipants.class), nte.get(EcologyZones.class), photoStore,
                nte.get(EcologySharedPhotoReceivers.class), nte.get(EcologyPendingIdentifications.class),
                nte.get(EcologyPhotoCommandImpl.class),
                nte.get(EcologyRecordKeptIdentificationTransaction.class));
    }

    /** The repository, with {@code extra} added to what {@code getBySightings} answers. */
    private static JournalRepository.SightingPhotoRepository alsoReading(
            JournalRepository.SightingPhotoRepository target, SightingPhoto extra) {
        return (JournalRepository.SightingPhotoRepository) Proxy.newProxyInstance(
                JournalRepository.SightingPhotoRepository.class.getClassLoader(),
                new Class<?>[]{JournalRepository.SightingPhotoRepository.class}, (proxy, called, args) -> {
                    Object answer;
                    try {
                        answer = called.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    if (called.getName().equals("getBySightings")) {
                        List<Object> more = new ArrayList<>((List<?>) answer);
                        more.add(extra);
                        return more;
                    }
                    return answer;
                });
    }

    @Test
    void correctById_appliesTheChangeToTheStoredSighting_readingItOnce() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;

        command.correct(PATRICK, id, stored -> stored.withNotes("Four bees, not three."));

        assertThat(query.sightings().getByName(id).orElseThrow().notes()).isEqualTo("Four bees, not three.");
    }

    @Test
    void correctById_byAnotherNaturalistOrForAMissingId_isRefusedAndCounted() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;

        assertThatThrownBy(() -> command.correct(DELIA, id, stored -> stored.withNotes("Not yours.")))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.correct(PATRICK, TestEcologyIdentifiers.NotFound.sighting,
                stored -> stored.withNotes("Nothing here.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void correctById_toAnUncataloguedParticipant_isRefusedAndChangesNothing() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting original = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> stored
                .withInteractions(List.of())
                .withParticipants(List.of(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)))))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(original);
    }

    @Test
    void correctById_aChangeThatMovesTheId_isRefusedCountedAndWritesNothing() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting original = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> new Sighting(SightingId.create(),
                stored.observedBy(), stored.participants(), stored.interactions(), stored.observedOn(),
                stored.zone(), stored.subZone(), stored.area(), "Moved.", stored.identification())))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correct.idUnchanged")).hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(original);
    }

    @Test
    void record_inAnotherNaturalistsPrivateZone_isRefusedAsUnknown() {
        assertThatThrownBy(() -> command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)),
                List.of(), WHEN, TestZoneIdentifiers.Zone.DeliaPond.id, null, null))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_inAZoneSharedWithEveryone_isAccepted() {
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);

        SightingId id = command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)),
                List.of(), WHEN, TestZoneIdentifiers.Zone.DeliaPond.id, null, null);

        assertThat(query.sightings().getByName(id).orElseThrow().zone())
                .isEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void update_keepingAZoneNoLongerShared_saves() {
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        SightingId id = command.record(PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)),
                List.of(), WHEN, TestZoneIdentifiers.Zone.DeliaPond.id, null, null);
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);

        command.correct(PATRICK, id, stored -> stored.withNotes("Still there."));

        Sighting saved = query.sightings().getByName(id).orElseThrow();
        assertThat(saved.notes()).isEqualTo("Still there.");
        assertThat(saved.zone()).isEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void update_movingToAPrivateZone_isRefused() {
        SightingId id = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Sighting original = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id,
                stored -> stored.withZone(TestZoneIdentifiers.Zone.DeliaPond.id)))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(original);
    }

    // ---- correcting an identification ------------------------------------------------------------------------

    /**
     * The larvae's first photo, shared for the pipevine swallowtail: its share is SHARED and its swallowtail page lists
     * it, as an approval leaves them.
     */
    private SightingPhoto sharedLarvaePhoto() {
        SightingPhotoId photoId = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        JournalRepository.SightingPhotoRepository photos = nte.get(JournalRepository.SightingPhotoRepository.class);
        SightingPhoto shared = photos.getByName(photoId).orElseThrow().withShare(new PhotoShare(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.SHARED, Instant.parse("2026-04-05T09:00:00Z"),
                Instant.parse("2026-04-06T09:00:00Z"), null));
        photos.update(shared);
        receivers.list(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, shared.photo());
        return shared;
    }

    @Test
    void correctIdentification_sharedPhoto_movesToTheNewRankSamePhoto() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto before = sharedLarvaePhoto();
        Sighting stored = query.sightings().getByName(id).orElseThrow();

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS);

        Sighting corrected = query.sightings().getByName(id).orElseThrow();
        assertThat(corrected.participants()).extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.BATTUS, EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
        assertThat(corrected.interactions()).containsExactly(new Interaction(EcologyFixtureRefs.BATTUS,
                stored.interactions().getFirst().kind(), EcologyFixtureRefs.CALIFORNIA_PIPEVINE));
        SightingPhoto moved = query.photos().getByName(before.id()).orElseThrow();
        assertThat(moved.photo()).isEqualTo(before.photo());
        assertThat(moved.shows()).containsExactly(EcologyFixtureRefs.BATTUS);
        assertThat(moved.share().subject()).isEqualTo(EcologyFixtureRefs.BATTUS);
        assertThat(moved.share().status()).isEqualTo(ShareStatus.SHARED);
        assertThat(receivers.calls()).containsExactly("share battus", "withdraw battus-philenor");
        assertThat(receivers.shared()).containsExactly(new EcologyRecordingSharedPhotoReceivers.Shared(
                EcologyFixtureRefs.BATTUS, before.photo(), PATRICK, stored.observedOn()));
        assertThat(receivers.listed()).containsExactly(
                new EcologyRecordingSharedPhotoReceivers.Listing(EcologyFixtureRefs.BATTUS, before.photo()));
        assertThat(photoQuery.byId(before.photo())).isPresent();
    }

    @Test
    void correctIdentification_toGenus_movesUpTheTree() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Sighting stored = query.sightings().getByName(id).orElseThrow();

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.PAPILIONIDAE);

        Sighting corrected = query.sightings().getByName(id).orElseThrow();
        assertThat(corrected.participants().getFirst())
                .isEqualTo(new Participant(EcologyFixtureRefs.PAPILIONIDAE, stored.participants().getFirst().count(),
                        stored.participants().getFirst().stage()));
        assertThat(query.photos().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id)
                .orElseThrow().shows()).containsExactly(EcologyFixtureRefs.PAPILIONIDAE);
        assertThat(receivers.calls()).isEmpty();
    }

    @Test
    void correctIdentification_acrossDomains_insectToArachnid() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto before = sharedLarvaePhoto();

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.YELLOW_GARDEN_SPIDER);

        SightingPhoto moved = query.photos().getByName(before.id()).orElseThrow();
        assertThat(moved.shows()).containsExactly(EcologyFixtureRefs.YELLOW_GARDEN_SPIDER);
        assertThat(moved.share().subject()).isEqualTo(EcologyFixtureRefs.YELLOW_GARDEN_SPIDER);
        assertThat(receivers.calls()).containsExactly("share argiope-aurantia", "withdraw battus-philenor");
        assertThat(receivers.listed()).containsExactly(new EcologyRecordingSharedPhotoReceivers.Listing(
                EcologyFixtureRefs.YELLOW_GARDEN_SPIDER, before.photo()));
    }

    @Test
    void correctIdentification_submitted_subjectFollows() {
        SightingId id = TestEcologyIdentifiers.Sightings.EggLaying.id;
        SightingPhoto before = query.photos()
                .getByName(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id).orElseThrow();

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS);

        SightingPhoto moved = query.photos().getByName(before.id()).orElseThrow();
        assertThat(moved.shows()).containsExactly(EcologyFixtureRefs.BATTUS);
        assertThat(moved.share()).isEqualTo(new PhotoShare(EcologyFixtureRefs.BATTUS, ShareStatus.SUBMITTED,
                before.share().submittedOn(), null, null));
        assertThat(receivers.calls()).isEmpty();
    }

    @Test
    void correctIdentification_toExistingParticipant_merges() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        Participant pipevine = stored.participants().get(1);

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.CALIFORNIA_PIPEVINE);

        Sighting corrected = query.sightings().getByName(id).orElseThrow();
        assertThat(corrected.participants()).containsExactly(pipevine);
        // the swallowtail eating the pipevine would be the pipevine eating itself: it goes
        assertThat(corrected.interactions()).isEmpty();
        assertThat(query.photos().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id)
                .orElseThrow().shows()).containsExactly(EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
    }

    @Test
    void correctIdentification_retryAfterWithdrawFails_finishesTheMove() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto before = sharedLarvaePhoto();
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        receivers.failNextWithdraw();

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.BATTUS))
                .isInstanceOf(IllegalStateException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.photoWithdraw")).hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);
        assertThat(query.photos().getByName(before.id()).orElseThrow()).isEqualTo(before);

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS);

        assertThat(query.photos().getByName(before.id()).orElseThrow().share().subject())
                .isEqualTo(EcologyFixtureRefs.BATTUS);
        assertThat(receivers.listed()).containsExactly(
                new EcologyRecordingSharedPhotoReceivers.Listing(EcologyFixtureRefs.BATTUS, before.photo()));
    }

    @Test
    void correctIdentification_journalWriteFails_movesTheListingBack_andARetryMovesIt() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto before = sharedLarvaePhoto();
        Sighting stored = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> failingJournalWriteOnce().correctIdentification(PATRICK, id,
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The journal could not be written.");

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.correctionWrite"))
                .hasSize(1);
        assertThat(receivers.calls()).containsExactly(
                "share battus", "withdraw battus-philenor", "share battus-philenor", "withdraw battus");
        assertThat(receivers.listed()).containsExactly(new EcologyRecordingSharedPhotoReceivers.Listing(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, before.photo()));
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);
        assertThat(query.photos().getByName(before.id()).orElseThrow()).isEqualTo(before);

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS);

        assertThat(query.photos().getByName(before.id()).orElseThrow().share().subject())
                .isEqualTo(EcologyFixtureRefs.BATTUS);
        assertThat(receivers.listed()).containsExactly(
                new EcologyRecordingSharedPhotoReceivers.Listing(EcologyFixtureRefs.BATTUS, before.photo()));
    }

    @Test
    void correctIdentification_journalWriteAndShareBackFail_leavesTheListingOnTheNewRank_andARetryFinishes() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        SightingPhoto before = sharedLarvaePhoto();
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        receivers.failNextShareOf(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);

        assertThatThrownBy(() -> failingJournalWriteOnce().correctIdentification(PATRICK, id,
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The journal could not be written.");

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.photoShareBack"))
                .hasSize(1);
        assertThat(receivers.calls()).containsExactly("share battus", "withdraw battus-philenor");
        assertThat(receivers.listed()).containsExactly(
                new EcologyRecordingSharedPhotoReceivers.Listing(EcologyFixtureRefs.BATTUS, before.photo()));
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.BATTUS);

        assertThat(query.photos().getByName(before.id()).orElseThrow().share().subject())
                .isEqualTo(EcologyFixtureRefs.BATTUS);
        assertThat(query.sightings().getByName(id).orElseThrow().participants()).extracting(Participant::subject)
                .contains(EcologyFixtureRefs.BATTUS)
                .doesNotContain(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
        assertThat(receivers.listed()).containsExactly(
                new EcologyRecordingSharedPhotoReceivers.Listing(EcologyFixtureRefs.BATTUS, before.photo()));
    }

    /** The sighting command over a correction transaction whose first write fails, as a database that refused would. */
    private EcologySightingCommandImpl failingJournalWriteOnce() {
        AtomicBoolean failed = new AtomicBoolean();
        EcologyCorrectSightingTransaction failing = new EcologyCorrectSightingTransaction(
                nte.get(JournalRepository.SightingRepository.class),
                nte.get(JournalRepository.SightingPhotoRepository.class)) {
            @Override
            protected void doExecute(SightingCorrection correction) {
                if (failed.compareAndSet(false, true)) {
                    throw new IllegalStateException("The journal could not be written.");
                }
                super.doExecute(correction);
            }
        };
        return new EcologySightingCommandImpl(
                nte.get(JournalRepository.SightingRepository.class),
                nte.get(JournalRepository.SightingPhotoRepository.class), failing,
                nte.get(EcologyDeleteSightingTransaction.class), nte.get(EcologyParticipants.class),
                nte.get(EcologyZones.class), photoStore, nte.get(EcologySharedPhotoReceivers.class),
                nte.get(EcologyPendingIdentifications.class), nte.get(EcologyPhotoCommandImpl.class),
                nte.get(EcologyRecordKeptIdentificationTransaction.class));
    }

    @Test
    void correctIdentification_otherNaturalists_notFound() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Sighting stored = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correctIdentification(DELIA, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.BATTUS))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.ownedByViewer"))
                .hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);
    }

    @Test
    void correctIdentification_fromNotAParticipant_isRefusedAndCounted() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.HONEY_BEE,
                EcologyFixtureRefs.BATTUS))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.fromIsParticipant"))
                .hasSize(1);
    }

    @Test
    void correctIdentification_breakingBothRules_reportsBoth() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Sighting stored = query.sightings().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.HONEY_BEE,
                EcologyFixtureRefs.HONEY_BEE))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.fromIsParticipant"))
                .hasSize(1);
        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.toDiffers")).hasSize(1);
        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);
    }

    @Test
    void correctIdentification_toTheSameOrganism_isRefused() {
        assertThatThrownBy(() -> command.correctIdentification(PATRICK,
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.toDiffers")).hasSize(1);
    }

    @Test
    void correctIdentification_toAnUncataloguedOrganism_isRefusedAndWritesNothing() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        sharedLarvaePhoto();

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                EcologyFixtureRefs.WHITE_CLOVER))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(receivers.calls()).isEmpty();
    }

    @Test
    void correctIdentification_toAnswered_correctsToWhatItAnswers() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        AtomicInteger asked = new AtomicInteger();

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, () -> {
            asked.incrementAndGet();
            return EcologyFixtureRefs.BATTUS;
        });

        assertThat(asked).hasValue(1);
        assertThat(query.sightings().getByName(id).orElseThrow().participants()).extracting(Participant::subject)
                .containsExactly(EcologyFixtureRefs.BATTUS, EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
    }

    @Test
    void correctIdentification_toAnswered_fromNotAParticipant_neverAsks() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        AtomicInteger asked = new AtomicInteger();

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.HONEY_BEE, () -> {
            asked.incrementAndGet();
            return EcologyFixtureRefs.BATTUS;
        }))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(asked).hasValue(0);
        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.fromIsParticipant"))
                .hasSize(1);
    }

    @Test
    void correctIdentification_toAnswered_otherNaturalists_neverAsks() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        AtomicInteger asked = new AtomicInteger();

        assertThatThrownBy(() -> command.correctIdentification(DELIA, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                () -> {
                    asked.incrementAndGet();
                    return EcologyFixtureRefs.BATTUS;
                }))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(asked).hasValue(0);
    }

    @Test
    void correctIdentification_toAnswered_whatItThrowsReachesTheCaller_andNothingIsWritten() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
        Sighting stored = query.sightings().getByName(id).orElseThrow();
        IllegalStateException refused = new IllegalStateException("the catalogue refused the page");

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                () -> {
                    throw refused;
                }))
                .isSameAs(refused);

        assertThat(query.sightings().getByName(id).orElseThrow()).isEqualTo(stored);
        assertThat(receivers.calls()).isEmpty();
    }

    @Test
    void correctIdentification_toAnswered_aRankTheCatalogueDoesNotHoldYet_isCorrectedTo() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;

        command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                () -> EcologyFixtureRefs.WHITE_CLOVER);

        assertThat(query.sightings().getByName(id).orElseThrow().participants()).extracting(Participant::subject)
                .contains(EcologyFixtureRefs.WHITE_CLOVER)
                .doesNotContain(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
    }

    @Test
    void correctIdentification_toAnswered_fromNotAParticipant_isCountedOnce() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.HONEY_BEE,
                () -> EcologyFixtureRefs.BATTUS))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.fromIsParticipant"))
                .hasSize(1);
    }

    @Test
    void correctIdentification_toAnswered_fromItself_isRefused() {
        SightingId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;

        assertThatThrownBy(() -> command.correctIdentification(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                () -> EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologySightingCommandImpl.correctIdentification.toDiffers")).hasSize(1);
    }

    @Test
    void record_anInvalidParticipantOrInteraction_isRefusedAsAnArgument() {
        Participant bee = new Participant(EcologyFixtureRefs.HONEY_BEE, null, null);

        assertThatThrownBy(() -> command.record(PATRICK, List.of(bee, new Participant(EcologyFixtureRefs.BORAGE, 0, null)),
                List.of(), WHEN, null, null, null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> command.record(PATRICK, List.of(bee),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE, null, EcologyFixtureRefs.BORAGE)), WHEN, null, null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violationsUnder("EcologySightingCommandImpl.record.participants")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("EcologySightingCommandImpl.record.interactions")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("EcologySightingCommandImpl.record.sighting")).isEmpty();
    }
}
