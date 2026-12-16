package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.TestPhotosIdentifiers;
import com.naturalist.photos.Visibility;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyPhotoCommandImplTest {

    private static final byte[] JPEG = ImageFixtures.decodableJpeg();
    private static final byte[] HEIC = {
            0, 0, 0, 24, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c', 0, 0, 0, 0, 'm', 'i', 'f', '1'};
    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final SightingId BEE_ON_BORAGE = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;

    private static final SightingId PIPEVINE = TestEcologyIdentifiers.Sightings.PipevineLarvae.id;
    private static final SightingId EGG_LAYING = TestEcologyIdentifiers.Sightings.EggLaying.id;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    Path imageRoot = newImageRoot();

    EcologyRecordingImageStore store = new EcologyRecordingImageStore(
            new FilesystemImageStore(imageRoot, Resilience.noOp()));
    @Fake
    ImageStore imageStore = store;
    @Wired
    JournalCommand.PhotoCommand command;
    @Wired
    JournalQuery query;
    @Wired
    JournalRepository.SightingRepository sightings;
    @Wired
    JournalRepository.SightingPhotoRepository photoRepository;
    @Wired
    PhotoQuery photoQuery;
    @Wired
    PhotoCommand photoStore;
    @Wired
    PhotoReviewCommand reviewCommand;

    @Test
    void add_storesOnePrivatePhotoOfTheNaturalist_andTheRowReferringToIt() {
        SightingPhotoId id = command.add(PATRICK, BEE_ON_BORAGE, ImageUpload.of(JPEG));

        SightingPhoto photo = query.photos().getByName(id).orElseThrow();
        assertThat(photo.sightingId()).isEqualTo(BEE_ON_BORAGE);
        Photo stored = photoQuery.byId(photo.photo()).orElseThrow();
        assertThat(stored.owner()).isEqualTo(PATRICK);
        assertThat(stored.visibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, stored.file())).isPresent();
        assertThat(store.stored).containsExactly(stored.file());
    }

    @Test
    void addAll_storesEveryUpload_readingTheSightingOnce() {
        List<SightingPhotoId> ids = command.addAll(PATRICK, BEE_ON_BORAGE,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(query.photos().getByName(ids.get(0))).isPresent();
        assertThat(query.photos().getByName(ids.get(1))).isPresent();
    }

    @Test
    void addAll_skipsAnUploadTheStoreRefuses_andStoresTheRest() {
        List<SightingPhotoId> ids = command.addAll(PATRICK, BEE_ON_BORAGE,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(ImageFixtures.corruptBodyPng()), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(store.stored).hasSize(2);
        assertThat(store.deleted).isEmpty();
    }

    @Test
    void addAll_skipsAnUploadThatStripsToNoImage_andStoresTheRest() throws IOException {
        List<SightingPhotoId> ids = command.addAll(PATRICK, BEE_ON_BORAGE,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(ImageFixtures.jpeg()), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(query.photos().forSightings(Set.of(BEE_ON_BORAGE)).size()).isEqualTo(2);
        assertThat(store.stored).hasSize(2);
        ids.forEach(id -> command.remove(PATRICK, id));
        assertThat(filesUnder(imageRoot)).as("no file was orphaned by the refused upload").isEmpty();
    }

    @Test
    void addAll_toASightingWithOneParticipant_tagsEveryPhotoWithIt() {
        Sighting lone = new Sighting(SightingId.create(), PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)), List.of(),
                Instant.parse("2026-06-01T10:00:00Z"), null, null, null, null, null);
        sightings.insert(lone);

        List<SightingPhotoId> ids = command.addAll(PATRICK, lone.id(), List.of(ImageUpload.of(JPEG), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(query.photos().getByName(ids.get(0)).orElseThrow().shows()).containsExactly(EcologyFixtureRefs.HONEY_BEE);
        assertThat(query.photos().getByName(ids.get(1)).orElseThrow().shows()).containsExactly(EcologyFixtureRefs.HONEY_BEE);
    }

    @Test
    void addAll_toAnotherNaturalistsSighting_storesNothing() {
        assertThatThrownBy(() -> command.addAll(DELIA, BEE_ON_BORAGE, List.of(ImageUpload.of(JPEG))))
                .isInstanceOf(EntryNotFoundException.class);
    }

    @Test
    void add_toASightingWithOneParticipant_tagsThePhotoWithIt() {
        Sighting lone = new Sighting(SightingId.create(), PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)), List.of(),
                Instant.parse("2026-06-01T10:00:00Z"), null, null, null, null, null);
        sightings.insert(lone);

        SightingPhotoId id = command.add(PATRICK, lone.id(), ImageUpload.of(JPEG));

        assertThat(query.photos().getByName(id).orElseThrow().shows())
                .containsExactly(EcologyFixtureRefs.HONEY_BEE);
    }

    @Test
    void add_toASightingWithTwoParticipants_leavesThePhotoUntagged() {
        SightingPhotoId id = command.add(PATRICK, BEE_ON_BORAGE, ImageUpload.of(JPEG));

        assertThat(query.photos().getByName(id).orElseThrow().shows()).isEmpty();
    }

    @Test
    void tag_withParticipantsOfTheSighting_replacesTheTags() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;

        command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE));

        assertThat(query.photos().getByName(id).orElseThrow().shows())
                .containsExactly(EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
    }

    @Test
    void tag_withASubjectThatIsNotAParticipant_isRefusedAndChangesNothing() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.HONEY_BEE)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.tagsAreParticipants")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void tag_aPhotoOfAnotherSighting_isNotFoundCountedAndLeavesTheTagsAlone() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.tag(PATRICK, BEE_ON_BORAGE, id, List.<EntityRef>of()))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.photoOfSighting")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void tag_aStrangersPhoto_isNotFound() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.tag(DELIA, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE)))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.tag(PATRICK, PIPEVINE, TestEcologyIdentifiers.NotFound.photo, List.<EntityRef>of()))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.entryFound")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void submit_taggedPhoto_isSubmitted() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id;
        command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE));
        Instant before = Instant.now();

        command.submit(PATRICK, id, EcologyFixtureRefs.CALIFORNIA_PIPEVINE);

        PhotoShare share = query.photos().getByName(id).orElseThrow().share();
        assertThat(share).isNotNull();
        assertThat(share.subject()).isEqualTo(EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
        assertThat(share.status()).isEqualTo(ShareStatus.SUBMITTED);
        assertThat(share.submittedOn()).isBetween(before, Instant.now());
        assertThat(share.reviewedOn()).isNull();
        assertThat(share.note()).isNull();
    }

    @Test
    void submit_untaggedSubject_refused() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.submit(PATRICK, id, EcologyFixtureRefs.CALIFORNIA_PIPEVINE))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.submit.subjectShown")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void submit_alreadySubmitted_refused() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();
        assertThat(before.share()).extracting(PhotoShare::status).isEqualTo(ShareStatus.SUBMITTED);

        assertThatThrownBy(() -> command.submit(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.submit.notAlreadySubmitted")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void submit_shared_refused() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto stored = query.photos().getByName(id).orElseThrow();
        photoRepository.update(stored.withShare(new PhotoShare(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                ShareStatus.SHARED, Instant.parse("2026-04-05T09:00:00Z"), Instant.parse("2026-04-06T09:00:00Z"),
                null)));

        assertThatThrownBy(() -> command.submit(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.submit.notAlreadySubmitted")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow().share()).extracting(PhotoShare::status)
                .isEqualTo(ShareStatus.SHARED);
    }

    @Test
    void submit_returned_canResubmit() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto stored = query.photos().getByName(id).orElseThrow();
        photoRepository.update(stored.withShare(new PhotoShare(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                ShareStatus.RETURNED, Instant.parse("2026-04-05T09:00:00Z"), Instant.parse("2026-04-06T09:00:00Z"),
                "Too dark to see the tubercles.")));

        command.submit(PATRICK, id, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);

        PhotoShare share = query.photos().getByName(id).orElseThrow().share();
        assertThat(share).isNotNull();
        assertThat(share.status()).isEqualTo(ShareStatus.SUBMITTED);
        assertThat(share.submittedOn()).isAfter(Instant.parse("2026-04-06T09:00:00Z"));
        assertThat(share.reviewedOn()).isNull();
        assertThat(share.note()).isNull();
    }

    @Test
    void submit_otherNaturalistsPhoto_notFound() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id;
        command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE));
        SightingPhoto before = query.photos().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.submit(DELIA, id, EcologyFixtureRefs.CALIFORNIA_PIPEVINE))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.submit(PATRICK, TestEcologyIdentifiers.NotFound.photo,
                EcologyFixtureRefs.CALIFORNIA_PIPEVINE))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.submit.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.submit.entryFound")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void tag_droppingTheSubjectOfASubmittedShare_isRefusedAndChangesNothing() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
        SightingPhoto before = query.photos().getByName(id).orElseThrow();
        assertThat(before.share()).extracting(PhotoShare::status).isEqualTo(ShareStatus.SUBMITTED);

        assertThatThrownBy(() -> command.tag(PATRICK, EGG_LAYING, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE)))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.shareSubjectKept")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(before);
    }

    @Test
    void tag_droppingTheSubjectOfASharedShare_isRefusedAndChangesNothing() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        SightingPhoto shared = query.photos().getByName(id).orElseThrow().withShare(new PhotoShare(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.SHARED, Instant.parse("2026-04-05T09:00:00Z"),
                Instant.parse("2026-04-06T09:00:00Z"), null));
        photoRepository.update(shared);

        assertThatThrownBy(() -> command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE)))
                .isInstanceOf(ShareSubjectRemovedException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.tag.shareSubjectKept")).hasSize(1);
        assertThat(query.photos().getByName(id).orElseThrow()).isEqualTo(shared);
    }

    @Test
    void tag_droppingTheSubjectOfAReturnedShare_clearsTheShare() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        photoRepository.update(query.photos().getByName(id).orElseThrow().withShare(new PhotoShare(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.RETURNED, Instant.parse("2026-04-05T09:00:00Z"),
                Instant.parse("2026-04-06T09:00:00Z"), "Too dark to see the tubercles.")));

        command.tag(PATRICK, PIPEVINE, id, List.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE));

        SightingPhoto retagged = query.photos().getByName(id).orElseThrow();
        assertThat(retagged.shows()).containsExactly(EcologyFixtureRefs.CALIFORNIA_PIPEVINE);
        assertThat(retagged.share()).isNull();
    }

    @Test
    void tag_keepingTheSharedSubject_keepsTheShare() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
        PhotoShare share = query.photos().getByName(id).orElseThrow().share();

        command.tag(PATRICK, EGG_LAYING, id,
                List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.CALIFORNIA_PIPEVINE));

        assertThat(query.photos().getByName(id).orElseThrow().share()).isEqualTo(share);
    }

    @Test
    void add_toAnotherNaturalistsSighting_isRefusedCountedAndStoresNothing() throws IOException {
        assertThatThrownBy(() -> command.add(DELIA, BEE_ON_BORAGE, ImageUpload.of(JPEG)))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.add.ownedByViewer")).hasSize(1);
        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void add_toAMissingSighting_isRefusedAndCounted() throws IOException {
        assertThatThrownBy(() -> command.add(PATRICK, TestEcologyIdentifiers.NotFound.sighting,
                ImageUpload.of(JPEG)))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.add.entryFound")).hasSize(1);
        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void add_invalidUpload_storesNothing() throws IOException {
        assertThatThrownBy(() -> command.add(PATRICK, BEE_ON_BORAGE, ImageUpload.of(HEIC)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(query.photos().forSightings(Set.of(BEE_ON_BORAGE)).size()).isZero();
        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void add_whenTheRepositoryInsertThrows_releasesTheStoredPhotoAndLeavesNoRow() throws IOException {
        JournalCommand.PhotoCommand failing = new EcologyPhotoCommandImpl(sightings,
                new ThrowingOnInsert(photoRepository), photoStore);

        assertThatThrownBy(() -> failing.add(PATRICK, BEE_ON_BORAGE, ImageUpload.of(JPEG)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("boom");

        assertThat(store.stored).hasSize(1);
        assertThat(store.deleted).isEqualTo(store.stored);
        assertThat(filesUnder(imageRoot)).isEmpty();
        assertThat(query.photos().forSightings(Set.of(BEE_ON_BORAGE)).size()).isZero();
        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.add.photoInsert")).hasSize(1);
        assertThat(nte.counts().violations("PhotoCommandImpl.release.photoFound")).isEmpty();
    }

    /** A shared photo is on its organism's public page, which refers to the same stored photo: only the row goes. */
    @Test
    void remove_sharedPhoto_staysPublic() {
        SightingPhotoId shared = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
        PhotoId stored = query.photos().getByName(shared).orElseThrow().photo();
        reviewCommand.approve(shared);

        command.remove(PATRICK, shared);

        assertThat(query.photos().getByName(shared)).isEmpty();
        assertThat(photoQuery.byId(stored)).get().extracting(Photo::visibility).isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void remove_deletesTheRow_thenReleasesItsPhoto() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        PhotoId photo = query.photos().getByName(id).orElseThrow().photo();
        assertThat(photo).isEqualTo(TestPhotosIdentifiers.Photo.PipevineLarvaeFirst.id);
        FileName file = photoQuery.byId(photo).orElseThrow().file();

        command.remove(PATRICK, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(photoQuery.byId(photo)).isEmpty();
        assertThat(store.deleted).containsExactly(file);
    }

    @Test
    void remove_whenTheReleaseFails_theRowIsGone_andTheFailureIsCountedNotThrown() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;
        JournalCommand.PhotoCommand failing = new EcologyPhotoCommandImpl(sightings, photoRepository,
                new ThrowingOnRelease(photoStore));

        failing.remove(PATRICK, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.remove.photoRelease")).hasSize(1);
    }

    @Test
    void remove_byAnotherNaturalist_isRefusedCountedAndRemovesNothing() {
        SightingPhotoId id = TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id;

        assertThatThrownBy(() -> command.remove(DELIA, id)).isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.remove.ownedByViewer")).hasSize(1);
        assertThat(query.photos().getByName(id)).isPresent();
        assertThat(photoQuery.byId(TestPhotosIdentifiers.Photo.PipevineLarvaeFirst.id)).isPresent();
        assertThat(store.deleted).isEmpty();
    }

    @Test
    void remove_missingId_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.remove(PATRICK, TestEcologyIdentifiers.NotFound.photo))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyPhotoCommandImpl.remove.entryFound")).hasSize(1);
    }

    /** The photo repository, with an insert that fails. */
    private record ThrowingOnInsert(JournalRepository.SightingPhotoRepository inner)
            implements JournalRepository.SightingPhotoRepository {

        @Override
        public List<SightingPhoto> getBySightings(Set<SightingId> sightings) {
            return inner.getBySightings(sightings);
        }

        @Override
        public Page<SightingPhoto> getByShareStatus(ShareStatus status, PageRequest request) {
            return inner.getByShareStatus(status, request);
        }

        @Override
        public void delete(SightingPhotoId id) {
            inner.delete(id);
        }

        @Override
        public void deleteBySighting(SightingId sighting) {
            inner.deleteBySighting(sighting);
        }

        @Override
        public Optional<SightingPhoto> getByName(SightingPhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<SightingPhoto> getByEntityNameSet(Set<SightingPhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<SightingPhoto> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(SightingPhoto entity) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void update(SightingPhoto entity) {
            inner.update(entity);
        }

        @Override
        public SightingPhoto save(SightingPhoto entity) {
            return inner.save(entity);
        }
    }

    /** The photo store, with a release that fails. */
    private record ThrowingOnRelease(PhotoCommand inner) implements PhotoCommand {

        @Override
        public PhotoId store(@Nullable NaturalistName owner, ImageUpload upload, Visibility visibility) {
            return inner.store(owner, upload, visibility);
        }

        @Override
        public void publish(PhotoId id) {
            inner.publish(id);
        }

        @Override
        public void setVisibility(Set<PhotoId> ids, Visibility visibility) {
            inner.setVisibility(ids, visibility);
        }

        @Override
        public void release(PhotoId id) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void releaseAll(Set<PhotoId> ids) {
            throw new IllegalStateException("boom");
        }
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-photo-command");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Path> filesUnder(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }
}
