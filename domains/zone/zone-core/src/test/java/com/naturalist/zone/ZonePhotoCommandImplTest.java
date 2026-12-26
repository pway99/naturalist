package com.naturalist.zone;

import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.TestPhotosIdentifiers;
import com.naturalist.photos.Visibility;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZonePhotoCommandImplTest {

    private static final byte[] JPEG = ImageFixtures.decodableJpeg();
    private static final NaturalistName PATRICK = NaturalistName.of("patrick-way");
    private static final NaturalistName DELIA = NaturalistName.of("delia-durrell");
    private static final ZoneId BACKYARD = TestZoneIdentifiers.Zone.Backyard.id;
    private static final ZoneId BOX_1 = TestZoneIdentifiers.Zone.Box1.id;
    private static final LocalDate TAKEN_ON = LocalDate.of(2026, 6, 3);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake(ImageStore.class)
    ImageStoreMock store = new ImageStoreMock();
    @Wired
    ZoneCommand.PhotoCommand command;
    @Wired
    ZoneQuery query;
    @Wired
    ZoneRepository.PhotoRepository photoRepository;
    @Wired
    PhotoQuery photoQuery;
    @Wired
    PhotoCommand photoStore;

    @Test
    void addAll_toAPrivateZone_storesThePhotosPrivate() {
        nte.get(ZoneCommand.class).share(PATRICK, BACKYARD, ZoneSharing.PRIVATE);

        List<ZonePhotoId> ids = command.addAll(PATRICK, BACKYARD, TAKEN_ON, List.of(ImageUpload.of(JPEG)));

        ZonePhoto added = query.photos().getByName(ids.get(0)).orElseThrow();
        assertThat(photoQuery.byId(added.photo()).orElseThrow().visibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void addAll_byOwner_storesEachAndReturnsIds() {
        List<ZonePhotoId> ids = command.addAll(PATRICK, BACKYARD, TAKEN_ON,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        ZonePhoto first = query.photos().getByName(ids.get(0)).orElseThrow();
        assertThat(first.zone()).isEqualTo(BACKYARD);
        assertThat(first.takenOn()).isEqualTo(TAKEN_ON);
        assertThat(query.photos().getByName(ids.get(1))).isPresent();
        Photo stored = photoQuery.byId(first.photo()).orElseThrow();
        assertThat(stored.owner()).isEqualTo(PATRICK);
        assertThat(stored.visibility()).as("Backyard is shared with everyone").isEqualTo(Visibility.PUBLIC);
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, stored.file())).isPresent();
        assertThat(store.stored()).hasSize(2);
        assertThat(query.photos().forZone(BACKYARD).stream()).extracting(ZonePhoto::id).contains(ids.get(0), ids.get(1));
    }

    @Test
    void addAll_byOther_isRefused_andStoresNoFile() {
        assertThatThrownBy(() -> command.addAll(DELIA, BACKYARD, TAKEN_ON, List.of(ImageUpload.of(JPEG))))
                .isInstanceOf(NotZoneOwnerException.class);

        assertThat(nte.counts().violations("ZonePhotoCommandImpl.addAll.ownedByCaller")).hasSize(1);
        assertThat(store.stored()).isEmpty();
        assertThat(store.files()).isEmpty();
    }

    @Test
    void addAll_toAMissingZone_isRefused_andStoresNoFile() {
        assertThatThrownBy(() -> command.addAll(PATRICK, ZoneId.create(), TAKEN_ON, List.of(ImageUpload.of(JPEG))))
                .isInstanceOf(NotZoneOwnerException.class);

        assertThat(nte.counts().violations("ZonePhotoCommandImpl.addAll.zoneFound")).hasSize(1);
        assertThat(store.files()).isEmpty();
    }

    @Test
    void addAll_refusedUpload_isSkipped_othersStored() {
        List<ZonePhotoId> ids = command.addAll(PATRICK, BACKYARD, TAKEN_ON,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(ImageFixtures.corruptBodyPng()), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(store.stored()).hasSize(2);
        assertThat(store.deleted()).isEmpty();
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.addAll.photoStore")).hasSize(1);
    }

    @Test
    void addAll_uploadThatStripsToNoImage_isSkipped_andLeavesNoFile() {
        List<ZonePhotoId> ids = command.addAll(PATRICK, BACKYARD, TAKEN_ON,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(ImageFixtures.jpeg()), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(2);
        assertThat(store.stored()).hasSize(2);
        ids.forEach(id -> command.remove(PATRICK, BACKYARD, id));
        assertThat(store.files()).as("no file was orphaned by the refused upload").isEmpty();
    }

    @Test
    void addAll_whenTheRepositoryInsertThrows_skipsThePhoto_releasesItAndLeavesNoRow() {
        ZoneCommand.PhotoCommand failing = new ZonePhotoCommandImpl(
                nte.get(ZoneRepository.InfoRepository.class), new ThrowingOnInsert(photoRepository), photoStore);
        int before = query.photos().forZone(BACKYARD).size();

        List<ZonePhotoId> ids = failing.addAll(PATRICK, BACKYARD, TAKEN_ON, List.of(ImageUpload.of(JPEG)));

        assertThat(ids).isEmpty();
        assertThat(store.stored()).hasSize(1);
        assertThat(store.deleted()).isEqualTo(store.stored());
        assertThat(store.files()).isEmpty();
        assertThat(query.photos().forZone(BACKYARD).size()).isEqualTo(before);
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.addAll.photoStore")).hasSize(1);
    }

    @Test
    void addAll_whenTheStoreCannotWrite_skipsThatPhoto_othersStored() {
        store.failNextStore(new UncheckedIOException(new IOException("disk full")));

        List<ZonePhotoId> ids = command.addAll(PATRICK, BACKYARD, TAKEN_ON,
                List.of(ImageUpload.of(JPEG), ImageUpload.of(JPEG)));

        assertThat(ids).hasSize(1);
        assertThat(store.stored()).hasSize(1);
        assertThat(query.photos().getByName(ids.get(0))).isPresent();
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.addAll.photoStore")).hasSize(1);
    }

    @Test
    void addAll_nullArguments_areRefusedAndCounted() {
        assertThatThrownBy(() -> command.addAll(null, BACKYARD, TAKEN_ON, List.of()))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("owner");
        assertThatThrownBy(() -> command.addAll(PATRICK, null, TAKEN_ON, List.of()))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("zone");
        assertThatThrownBy(() -> command.addAll(PATRICK, BACKYARD, null, List.of()))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("takenOn");
        assertThatThrownBy(() -> command.addAll(PATRICK, BACKYARD, TAKEN_ON, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("uploads");
        assertThat(nte.counts().violationsUnder("ZonePhotoCommandImpl.addAll")).hasSize(4);
    }

    @Test
    void remove_deletesTheRow_thenReleasesItsPhoto() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        PhotoId photo = query.photos().getByName(id).orElseThrow().photo();
        assertThat(photo).isEqualTo(TestPhotosIdentifiers.Photo.BackyardApril.id);
        FileName file = photoQuery.byId(photo).orElseThrow().file();
        List<Boolean> rowPresentAtDelete = new ArrayList<>();
        store.beforeDelete(() -> rowPresentAtDelete.add(query.photos().getByName(id).isPresent()));

        command.remove(PATRICK, BACKYARD, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(photoQuery.byId(photo)).isEmpty();
        assertThat(store.deleted()).containsExactly(file);
        assertThat(rowPresentAtDelete).containsExactly(false);
    }

    @Test
    void remove_whenTheRowDeleteFails_keepsThePhoto() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        ZoneCommand.PhotoCommand failing = new ZonePhotoCommandImpl(
                nte.get(ZoneRepository.InfoRepository.class), new ThrowingOnDelete(photoRepository), photoStore);

        assertThatThrownBy(() -> failing.remove(PATRICK, BACKYARD, id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("boom");

        assertThat(store.deleted()).isEmpty();
        assertThat(query.photos().getByName(id)).isPresent();
        assertThat(photoQuery.byId(TestPhotosIdentifiers.Photo.BackyardApril.id)).isPresent();
    }

    @Test
    void remove_whenTheFileDeleteFails_rowIsGoneAndThePhotosDomainCountsIt() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        store.failDeletes(new IllegalStateException("disk"));

        command.remove(PATRICK, BACKYARD, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(nte.counts().violations("PhotoCommandImpl.release.fileDelete")).hasSize(1);
    }

    @Test
    void remove_whenTheReleaseFails_rowIsGoneAndTheFailureIsCountedNotThrown() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        ZoneCommand.PhotoCommand failing = new ZonePhotoCommandImpl(
                nte.get(ZoneRepository.InfoRepository.class), photoRepository, new ThrowingOnRelease(photoStore));

        failing.remove(PATRICK, BACKYARD, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.photoRelease")).hasSize(1);
    }

    @Test
    void remove_whenTheRowNamesNoPhoto_rowIsGoneAndNothingIsReleased() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        ZoneCommand.PhotoCommand command = new ZonePhotoCommandImpl(
                nte.get(ZoneRepository.InfoRepository.class), new NamingNoPhoto(photoRepository), photoStore);

        command.remove(PATRICK, BACKYARD, id);

        assertThat(query.photos().getByName(id)).isEmpty();
        assertThat(store.deleted()).isEmpty();
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.photo.photo")).hasSize(1);
        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.photoRelease")).isEmpty();
    }

    @Test
    void remove_byOther_isRefused() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;

        assertThatThrownBy(() -> command.remove(DELIA, BACKYARD, id)).isInstanceOf(NotZoneOwnerException.class);

        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.ownedByCaller")).hasSize(1);
        assertThat(query.photos().getByName(id)).isPresent();
        assertThat(store.deleted()).isEmpty();
    }

    @Test
    void remove_photoOfAnotherZone_isRefused() {
        ZonePhotoId backyards = TestZoneIdentifiers.Photo.BackyardApril.id;

        assertThatThrownBy(() -> command.remove(PATRICK, BOX_1, backyards)).isInstanceOf(NotZoneOwnerException.class);

        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.photoOfZone")).hasSize(1);
        assertThat(query.photos().getByName(backyards)).isPresent();
        assertThat(store.deleted()).isEmpty();
    }

    @Test
    void remove_missingPhoto_isRefused() {
        assertThatThrownBy(() -> command.remove(PATRICK, BACKYARD, TestZoneIdentifiers.Photo.NotFound.id))
                .isInstanceOf(NotZoneOwnerException.class);

        assertThat(nte.counts().violations("ZonePhotoCommandImpl.remove.photoFound")).hasSize(1);
    }

    @Test
    void remove_nullArguments_areRefusedAndCounted() {
        ZonePhotoId id = TestZoneIdentifiers.Photo.BackyardApril.id;
        assertThatThrownBy(() -> command.remove(null, BACKYARD, id))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("owner");
        assertThatThrownBy(() -> command.remove(PATRICK, null, id))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("zone");
        assertThatThrownBy(() -> command.remove(PATRICK, BACKYARD, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("photo");
        assertThat(nte.counts().violationsUnder("ZonePhotoCommandImpl.remove")).hasSize(3);
    }

    /** The photo repository, with a delete that fails. */
    private record ThrowingOnDelete(ZoneRepository.PhotoRepository inner) implements ZoneRepository.PhotoRepository {

        @Override
        public List<ZonePhoto> getByZone(ZoneId zone) {
            return inner.getByZone(zone);
        }

        @Override
        public void delete(ZonePhotoId id) {
            throw new IllegalStateException("boom");
        }

        @Override
        public Optional<ZonePhoto> getByName(ZonePhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<ZonePhoto> getByEntityNameSet(Set<ZonePhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<ZonePhoto> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(ZonePhoto entity) {
            inner.insert(entity);
        }

        @Override
        public void update(ZonePhoto entity) {
            inner.update(entity);
        }

        @Override
        public ZonePhoto save(ZonePhoto entity) {
            return inner.save(entity);
        }
    }

    /** The photo repository, with an insert that fails. */
    private record ThrowingOnInsert(ZoneRepository.PhotoRepository inner) implements ZoneRepository.PhotoRepository {

        @Override
        public List<ZonePhoto> getByZone(ZoneId zone) {
            return inner.getByZone(zone);
        }

        @Override
        public void delete(ZonePhotoId id) {
            inner.delete(id);
        }

        @Override
        public Optional<ZonePhoto> getByName(ZonePhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<ZonePhoto> getByEntityNameSet(Set<ZonePhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<ZonePhoto> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(ZonePhoto entity) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void update(ZonePhoto entity) {
            inner.update(entity);
        }

        @Override
        public ZonePhoto save(ZonePhoto entity) {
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

    /** The photo repository, with every row it reads by id naming no stored photo. */
    private record NamingNoPhoto(ZoneRepository.PhotoRepository inner) implements ZoneRepository.PhotoRepository {

        @Override
        public List<ZonePhoto> getByZone(ZoneId zone) {
            return inner.getByZone(zone);
        }

        @Override
        public void delete(ZonePhotoId id) {
            inner.delete(id);
        }

        @Override
        public Optional<ZonePhoto> getByName(ZonePhotoId name) {
            return inner.getByName(name).map(photo ->
                    new ZonePhoto(photo.id(), photo.zone(), photo.takenOn(), photo.dateAdded(), null));
        }

        @Override
        public List<ZonePhoto> getByEntityNameSet(Set<ZonePhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<ZonePhoto> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(ZonePhoto entity) {
            inner.insert(entity);
        }

        @Override
        public void update(ZonePhoto entity) {
            inner.update(entity);
        }

        @Override
        public ZonePhoto save(ZonePhoto entity) {
            return inner.save(entity);
        }
    }
}
