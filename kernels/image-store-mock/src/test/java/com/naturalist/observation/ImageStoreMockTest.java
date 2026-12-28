package com.naturalist.observation;

import com.naturalist.data.FileName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageStoreMockTest {

    private static final ImageUpload PHOTO = ImageUpload.of(ImageFixtures.decodableJpeg());
    private static final RuntimeException DISK = new IllegalStateException("disk");

    private final ImageStoreMock store = new ImageStoreMock();

    @Test
    void store_keepsThePhotoAsTheRealStoreDoes_andRecordsIt() throws Exception {
        ImageUpload located = ImageUpload.of(ImageFixtures.decodableJpeg(
                ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68)));

        FileName name = store.store("pond", located);

        byte[] kept = store.read("pond", name).orElseThrow().readAllBytes();
        assertThat(kept).isEqualTo(located.withoutMetadata().bytes());
        assertThat(store.read("pond", name, ImageVariant.TILE)).isPresent();
        assertThat(store.stored()).containsExactly(name);
        assertThat(store.uploads()).as("as handed over, its metadata included").containsExactly(located);
        assertThat(store.held("pond")).containsExactly(name);
        assertThat(store.files()).as("the photo and its tile").hasSize(2);
    }

    @Test
    void store_refusesWhatTheRealStoreRefuses_andRecordsOnlyTheCall() {
        assertThatThrownBy(() -> store.store("pond", ImageUpload.of(ImageFixtures.corruptBodyPng())))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(store.stored()).isEmpty();
        assertThat(store.uploads()).isEmpty();
        assertThat(store.files()).isEmpty();
        assertThat(store.calls()).containsExactly("store pond");
    }

    @Test
    void eachStoreHasADirectoryOfItsOwn() {
        store.store("pond", PHOTO);

        assertThat(new ImageStoreMock().files()).isEmpty();
    }

    @Test
    void failStores_failsEveryStore_untilItRecovers() {
        store.failStores(DISK);

        assertThatThrownBy(() -> store.store("pond", PHOTO)).isSameAs(DISK);
        assertThatThrownBy(() -> store.store("pond", PHOTO)).isSameAs(DISK);
        assertThat(store.stored()).isEmpty();
        assertThat(store.files()).isEmpty();

        store.recover();
        assertThat(store.store("pond", PHOTO)).isEqualTo(store.stored().getFirst());
    }

    @Test
    void failNextStore_failsOneStore() {
        store.failNextStore(DISK);

        assertThatThrownBy(() -> store.store("pond", PHOTO)).isSameAs(DISK);
        store.store("pond", PHOTO);

        assertThat(store.stored()).hasSize(1);
    }

    @Test
    void delete_removesThePhoto_andRecordsIt_heldOrNot() {
        FileName name = store.store("pond", PHOTO);
        FileName missing = FileName.of("missing.jpg");

        store.delete("pond", name);
        store.delete("pond", missing);

        assertThat(store.deleted()).containsExactly(name, missing);
        assertThat(store.held("pond")).isEmpty();
        assertThat(store.files()).isEmpty();
    }

    @Test
    void failDeletes_leavesTheFile_untilItRecovers() {
        FileName name = store.store("pond", PHOTO);
        store.failDeletes(DISK);

        assertThatThrownBy(() -> store.delete("pond", name)).isSameAs(DISK);
        assertThat(store.deleted()).isEmpty();
        assertThat(store.held("pond")).containsExactly(name);

        store.recover();
        store.delete("pond", name);
        assertThat(store.deleted()).containsExactly(name);
    }

    @Test
    void afterStore_runsOnceThePhotoIsWritten() {
        List<Integer> held = new ArrayList<>();
        store.afterStore(() -> held.add(store.held("pond").size()));

        store.store("pond", PHOTO);
        store.store("pond", PHOTO);

        assertThat(held).containsExactly(1, 2);
    }

    @Test
    void beforeDelete_runsWhileTheFileIsStillThere_evenWhenTheDeleteFails() {
        FileName name = store.store("pond", PHOTO);
        List<Integer> held = new ArrayList<>();
        store.beforeDelete(() -> held.add(store.held("pond").size())).failDeletes(DISK);

        assertThatThrownBy(() -> store.delete("pond", name)).isSameAs(DISK);
        store.recover();
        store.delete("pond", name);

        assertThat(held).containsExactly(1, 1);
    }

    @Test
    void calls_listsEveryCallButAReadInOrder() {
        store.requireStorable(PHOTO);
        FileName name = store.store("pond", PHOTO);
        store.read("pond", name);
        store.move("pond", "garden", name);
        store.delete("garden", name);

        assertThat(store.calls())
                .containsExactly("requireStorable", "store pond", "move pond garden", "delete garden");
    }

    @Test
    void aMissingFailureOrAction_isRefused() {
        assertThatThrownBy(() -> store.failStores(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.failNextStore(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.failDeletes(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.afterStore(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.beforeDelete(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void aCallWithABadArgument_isRefused_andNotRecorded() {
        assertThatThrownBy(() -> store.store(" ", PHOTO)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.store("pond", null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.requireStorable(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.read("pond", null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.delete("pond", null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> store.move("pond", null, FileName.of("a.jpg")))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(store.calls()).isEmpty();
    }
}
