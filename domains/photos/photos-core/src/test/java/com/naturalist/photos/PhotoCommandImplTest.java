package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoCommandImplTest {

    private static final byte[] JPEG = ImageFixtures.decodableJpeg();
    private static final NaturalistName PATRICK = NaturalistName.of("patrick-way");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    PhotoRecordingImageStore store = new PhotoRecordingImageStore("photo-command");
    @Fake
    ImageStore imageStore = store;
    @Wired
    PhotoCommand command;
    @Wired
    PhotoQuery query;
    @Wired
    PhotoRepository photoRepository;

    // =========================================================================
    // store
    // =========================================================================

    @Test
    void store_privatePhoto_writesTheFileInThePhotosSpaceThenTheRow() {
        PhotoId id = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);

        Photo photo = query.byId(id).orElseThrow();
        assertThat(photo.owner()).isEqualTo(PATRICK);
        assertThat(photo.visibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(photo.addedOn()).isNotNull();
        assertThat(store.stored).containsExactly(photo.file());
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, photo.file())).isPresent();
    }

    @Test
    void store_publicCataloguePhoto_needsNoOwner() {
        PhotoId id = command.store(null, ImageUpload.of(JPEG), Visibility.PUBLIC);

        assertThat(query.byId(id).orElseThrow().owner()).isNull();
    }

    @Test
    void store_stripsTheMetadata_soNoLocationIsKept() {
        byte[] located = ImageFixtures.decodableJpeg(
                ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, 1, 45.52, -122.68));
        assertThat(ImageUpload.of(located).gps()).as("the fixture carries a location").isPresent();

        PhotoId id = command.store(PATRICK, ImageUpload.of(located), Visibility.PRIVATE);

        byte[] kept = store.read(PhotoSettings.IMAGE_SPACE, query.byId(id).orElseThrow().file())
                .orElseThrow().readAllBytes();
        assertThat(ImageUpload.of(kept).gps()).isEmpty();
        assertThat(new String(kept, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
    }

    @Test
    void store_aPrivatePhotoWithNoOwner_isRefused_andStoresNoFile() throws IOException {
        assertThatThrownBy(() -> command.store(null, ImageUpload.of(JPEG), Visibility.PRIVATE))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("ownedOrPublic");

        assertThat(nte.counts().violations("PhotoCommandImpl.store.ownedOrPublic")).hasSize(1);
        assertThat(filesUnder(store.root)).isEmpty();
    }

    @Test
    void store_nullArguments_areRefusedAndCounted() {
        assertThatThrownBy(() -> command.store(PATRICK, null, Visibility.PRIVATE))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("upload");
        assertThatThrownBy(() -> command.store(PATRICK, ImageUpload.of(JPEG), null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("visibility");
        assertThat(store.stored).isEmpty();
    }

    @Test
    void store_anUploadTheStoreRefuses_isRethrown_andLeavesNoRowAndNoFile() throws IOException {
        long before = rowCount();

        assertThatThrownBy(() -> command.store(PATRICK, ImageUpload.of(ImageFixtures.corruptBodyPng()),
                Visibility.PRIVATE))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(rowCount()).isEqualTo(before);
        assertThat(filesUnder(store.root)).isEmpty();
    }

    @Test
    void store_anUploadThatStripsToNoImage_isRefused_andLeavesNoFile() throws IOException {
        assertThatThrownBy(() -> command.store(PATRICK, ImageUpload.of(ImageFixtures.jpeg()), Visibility.PRIVATE))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(filesUnder(store.root)).isEmpty();
    }

    @Test
    void store_whenTheRowInsertFails_deletesTheStoredFileAndRethrows() throws IOException {
        PhotoCommand failing = new PhotoCommandImpl(new ThrowingOnInsert(photoRepository), store);
        long before = rowCount();

        assertThatThrownBy(() -> failing.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE))
                .isInstanceOf(IllegalStateException.class).hasMessage("boom");

        assertThat(store.stored).hasSize(1);
        assertThat(store.deleted).isEqualTo(store.stored);
        assertThat(filesUnder(store.root)).isEmpty();
        assertThat(rowCount()).isEqualTo(before);
        assertThat(nte.counts().violations("PhotoCommandImpl.store.photoInsert")).hasSize(1);
    }

    // =========================================================================
    // publish
    // =========================================================================

    @Test
    void publish_aPrivatePhoto_makesItPublic() {
        command.publish(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id);

        assertThat(query.byId(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id).orElseThrow().visibility())
                .isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void publish_aPublicPhoto_leavesItAsItIs() {
        Photo before = query.byId(TestPhotosIdentifiers.Photo.CataloguePipevine.id).orElseThrow();

        command.publish(before.id());

        assertThat(query.byId(before.id())).contains(before);
    }

    @Test
    void publish_aMissingPhoto_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.publish(TestPhotosIdentifiers.Photo.NotFound.id))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("photoFound");
        assertThat(nte.counts().violations("PhotoCommandImpl.publish.photoFound")).hasSize(1);
    }

    @Test
    void publish_null_isRefused() {
        assertThatThrownBy(() -> command.publish(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("id");
    }

    // =========================================================================
    // release
    // =========================================================================

    @Test
    void release_deletesTheRowThenTheFile() {
        PhotoId id = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        FileName file = query.byId(id).orElseThrow().file();

        command.release(id);

        assertThat(query.byId(id)).isEmpty();
        assertThat(store.deleted).containsExactly(file);
        assertThat(store.read(PhotoSettings.IMAGE_SPACE, file)).isEmpty();
    }

    @Test
    void release_whenTheRowDeleteFails_keepsTheFile() {
        PhotoId id = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        PhotoCommand failing = new PhotoCommandImpl(new ThrowingOnDelete(photoRepository), store);

        assertThatThrownBy(() -> failing.release(id))
                .isInstanceOf(IllegalStateException.class).hasMessage("boom");

        assertThat(store.deleted).isEmpty();
        assertThat(query.byId(id)).isPresent();
    }

    @Test
    void release_whenTheFileDeleteFails_theRowIsGone_andTheFailureIsCountedNotThrown() {
        PhotoId id = TestPhotosIdentifiers.Photo.DeliasPond.id;
        store.deleteFailure = new IllegalStateException("disk");

        command.release(id);

        assertThat(query.byId(id)).isEmpty();
        assertThat(nte.counts().violations("PhotoCommandImpl.release.fileDelete")).hasSize(1);
    }

    @Test
    void release_aMissingPhoto_isANoOp() {
        command.release(TestPhotosIdentifiers.Photo.NotFound.id);

        assertThat(store.deleted).isEmpty();
    }

    @Test
    void release_null_isRefused() {
        assertThatThrownBy(() -> command.release(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("id");
    }

    @Test
    void release_aStoredRowThatIsNotValid_isDeleted_itsFileIsLeft_andItIsCounted() {
        Photo bad = invalidRow();
        PhotoCommand command = new PhotoCommandImpl(new InvalidRows(photoRepository, bad), store);

        command.release(bad.id());

        assertThat(query.byId(bad.id())).isEmpty();
        assertThat(store.deleted).isEmpty();
        assertThat(nte.counts().violations("PhotoCommandImpl.release.photo.ownedOrPublic")).isNotEmpty();
    }

    /** A stored row that breaks {@code ownedOrPublic}: private, and no one's. */
    private Photo invalidRow() {
        PhotoId id = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        Photo good = query.byId(id).orElseThrow();
        return new Photo(good.id(), null, good.addedOn(), good.file(), Visibility.PRIVATE);
    }

    // =========================================================================
    // releaseAll
    // =========================================================================

    @Test
    void releaseAll_deletesEveryRowThenEveryFile_inOneRead() {
        PhotoId first = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        PhotoId second = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        List<FileName> files = List.of(query.byId(first).orElseThrow().file(), query.byId(second).orElseThrow().file());

        command.releaseAll(Set.of(first, second));

        assertThat(query.byIds(Set.of(first, second)).size()).isZero();
        assertThat(store.deleted).containsExactlyInAnyOrderElementsOf(files);
    }

    @Test
    void releaseAll_withAMissingPhoto_releasesTheRest_andCountsTheMissingOneAtInfo() {
        command.releaseAll(Set.of(TestPhotosIdentifiers.Photo.DeliasPond.id, TestPhotosIdentifiers.Photo.NotFound.id));

        assertThat(query.byId(TestPhotosIdentifiers.Photo.DeliasPond.id)).isEmpty();
        assertThat(store.deleted).hasSize(1);
        assertThat(nte.counts().violations("PhotoCommandImpl.releaseAll.photosFound")).hasSize(1);
    }

    @Test
    void releaseAll_whenAFileDeleteFails_theRowsAreGone_andTheOtherFilesAreStillDeleted() {
        PhotoId first = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        PhotoId second = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        store.deleteFailure = new IllegalStateException("disk");

        command.releaseAll(Set.of(first, second));

        assertThat(query.byIds(Set.of(first, second)).size()).isZero();
        assertThat(nte.counts().violations("PhotoCommandImpl.releaseAll.fileDelete")).hasSize(2);
    }

    @Test
    void releaseAll_aStoredRowThatIsNotValid_isDeleted_itsFileIsLeft_andTheOthersFilesGo() {
        Photo bad = invalidRow();
        PhotoId other = command.store(PATRICK, ImageUpload.of(JPEG), Visibility.PRIVATE);
        FileName otherFile = query.byId(other).orElseThrow().file();
        PhotoCommand command = new PhotoCommandImpl(new InvalidRows(photoRepository, bad), store);

        command.releaseAll(Set.of(bad.id(), other));

        assertThat(query.byIds(Set.of(bad.id(), other)).size()).isZero();
        assertThat(store.deleted).containsExactly(otherFile);
        assertThat(nte.counts().violations("PhotoCommandImpl.releaseAll.photo.ownedOrPublic")).isNotEmpty();
    }

    @Test
    void releaseAll_nothing_readsNothing() {
        command.releaseAll(Set.of());

        assertThat(store.deleted).isEmpty();
    }

    @Test
    void releaseAll_null_isRefused() {
        assertThatThrownBy(() -> command.releaseAll(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("ids");
    }

    // =========================================================================
    // setVisibility
    // =========================================================================

    @Test
    void setVisibility_public_publishesEveryPhoto() {
        PhotoId swallowtail = TestPhotosIdentifiers.Photo.PatricksSwallowtail.id;
        PhotoId april = TestPhotosIdentifiers.Photo.PipevineLarvaeFirst.id;

        command.setVisibility(Set.of(swallowtail, april), Visibility.PUBLIC);

        assertThat(query.byIds(Set.of(swallowtail, april)).stream())
                .extracting(Photo::visibility).containsOnly(Visibility.PUBLIC).hasSize(2);
    }

    @Test
    void setVisibility_private_makesEveryPhotoPrivateAgain_andLeavesThoseAlreadyPrivate() {
        PhotoId bee = TestPhotosIdentifiers.Photo.PatricksSharedBee.id;
        PhotoId april = TestPhotosIdentifiers.Photo.BackyardApril.id;

        command.setVisibility(Set.of(bee, april), Visibility.PRIVATE);

        assertThat(query.byIds(Set.of(bee, april)).stream())
                .extracting(Photo::visibility).containsOnly(Visibility.PRIVATE).hasSize(2);
    }

    @Test
    void setVisibility_withAMissingPhoto_changesTheRest_andCountsTheMissingOneAtInfo() {
        command.setVisibility(Set.of(TestPhotosIdentifiers.Photo.PipevineLarvaeFirst.id,
                TestPhotosIdentifiers.Photo.NotFound.id), Visibility.PUBLIC);

        assertThat(query.byId(TestPhotosIdentifiers.Photo.PipevineLarvaeFirst.id).orElseThrow().visibility())
                .isEqualTo(Visibility.PUBLIC);
        assertThat(nte.counts().violations("PhotoCommandImpl.setVisibility.photosFound")).hasSize(1);
    }

    @Test
    void setVisibility_private_onAnOwnerlessCataloguePhoto_leavesItPublic_andCountsIt() {
        Photo pipevine = query.byId(TestPhotosIdentifiers.Photo.CataloguePipevine.id).orElseThrow();

        command.setVisibility(Set.of(pipevine.id(), TestPhotosIdentifiers.Photo.BackyardMayMorning.id),
                Visibility.PRIVATE);

        assertThat(query.byId(pipevine.id())).contains(pipevine);
        assertThat(nte.counts().violationsUnder("PhotoCommandImpl.setVisibility")).isNotEmpty();
    }

    @Test
    void setVisibility_nothing_isANoOp() {
        command.setVisibility(Set.of(), Visibility.PUBLIC);

        assertThat(nte.counts().violationsUnder("PhotoCommandImpl.setVisibility")).isEmpty();
    }

    @Test
    void setVisibility_nullArguments_areRefused() {
        assertThatThrownBy(() -> command.setVisibility(null, Visibility.PUBLIC))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("ids");
        assertThatThrownBy(() -> command.setVisibility(Set.of(TestPhotosIdentifiers.Photo.BackyardApril.id), null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("visibility");
    }

    private long rowCount() {
        return photoRepository.getPage(PageRequest.of(0, 100)).content().size();
    }

    private static List<Path> filesUnder(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    /** The photo repository, whose read of {@code bad}'s id returns {@code bad}: a stored row that is not valid. */
    private record InvalidRows(PhotoRepository inner, Photo bad) implements PhotoRepository {

        @Override
        public void delete(PhotoId id) {
            inner.delete(id);
        }

        @Override
        public void deleteAll(Set<PhotoId> ids) {
            inner.deleteAll(ids);
        }

        @Override
        public Optional<Photo> getByName(PhotoId name) {
            return name.equals(bad.id()) ? Optional.of(bad) : inner.getByName(name);
        }

        @Override
        public List<Photo> getByEntityNameSet(Set<PhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet).stream()
                    .map(photo -> photo.id().equals(bad.id()) ? bad : photo)
                    .toList();
        }

        @Override
        public Page<Photo> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(Photo entity) {
            inner.insert(entity);
        }

        @Override
        public void update(Photo entity) {
            inner.update(entity);
        }

        @Override
        public Photo save(Photo entity) {
            return inner.save(entity);
        }
    }

    /** The photo repository, with a delete that fails. */
    private record ThrowingOnDelete(PhotoRepository inner) implements PhotoRepository {

        @Override
        public void delete(PhotoId id) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void deleteAll(Set<PhotoId> ids) {
            throw new IllegalStateException("boom");
        }

        @Override
        public Optional<Photo> getByName(PhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<Photo> getByEntityNameSet(Set<PhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<Photo> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(Photo entity) {
            inner.insert(entity);
        }

        @Override
        public void update(Photo entity) {
            inner.update(entity);
        }

        @Override
        public Photo save(Photo entity) {
            return inner.save(entity);
        }
    }

    /** The photo repository, with an insert that fails. */
    private record ThrowingOnInsert(PhotoRepository inner) implements PhotoRepository {

        @Override
        public void insert(Photo entity) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void delete(PhotoId id) {
            inner.delete(id);
        }

        @Override
        public void deleteAll(Set<PhotoId> ids) {
            inner.deleteAll(ids);
        }

        @Override
        public Optional<Photo> getByName(PhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<Photo> getByEntityNameSet(Set<PhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<Photo> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void update(Photo entity) {
            inner.update(entity);
        }

        @Override
        public Photo save(Photo entity) {
            return inner.save(entity);
        }
    }
}
