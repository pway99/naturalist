package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoTestEntitySource;
import com.naturalist.plants.PlantSpeciesName;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Which rank photos a person may move, over the real photo store and one {@link RankPhotoKeeperMock}. */
class RankPhotoQueryImplTest {

    private static final NaturalistName ADDER = NaturalistName.of("patrick-way");
    private static final NaturalistName ANOTHER = NaturalistName.of("delia-durrell");
    private static final RankPhotoMover ADMIN = new RankPhotoMover(true, null);
    private static final RankPhotoMover NATURALIST = new RankPhotoMover(false, ADDER);

    /** photos.json: catalogue photos, which no naturalist owns. */
    private static final PhotoId ADDERS = photoId("019b2a00-0003-7000-8000-000000000003");
    private static final PhotoId ANOTHERS = photoId("019b2a00-2001-7000-8000-000000002001");
    private static final PhotoId NOBODYS = photoId("019b2a00-2002-7000-8000-000000002002");
    /** photos.json: Patrick's own public photo. */
    private static final PhotoId OWNED = photoId("019b2a00-0004-7000-8000-000000000004");

    private static final Map<PhotoId, Optional<NaturalistName>> GALLERY = Map.of(
            ADDERS, Optional.of(ADDER),
            ANOTHERS, Optional.of(ANOTHER),
            NOBODYS, Optional.empty(),
            OWNED, Optional.of(ADDER));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final RankPhotoKeeperMock plantPhotos = RankPhotoKeeperMock.plants();
    private final EntityRef pipevine = new EntityRef(plantPhotos.domain(),
            PlantSpeciesName.of("aristolochia-californica"));

    @BeforeEach
    void handOverTheKeeper() {
        nte.context(IdentificationTestContextInternal.class).keepers(List.of(plantPhotos));
    }

    @Test
    void movable_admin_everyCataloguePhoto() {
        assertThat(query().movable(ADMIN, GALLERY)).containsExactlyInAnyOrder(ADDERS, ANOTHERS, NOBODYS);
    }

    @Test
    void movable_naturalist_onlyTheirOwn() {
        assertThat(query().movable(NATURALIST, GALLERY)).containsExactly(ADDERS);
    }

    @Test
    void movable_leavesOutOwnedPhotos() {
        Map<PhotoId, Optional<NaturalistName>> owned = Map.of(OWNED, Optional.of(ADDER));

        assertThat(query().movable(ADMIN, owned)).isEmpty();
        assertThat(query().movable(NATURALIST, owned)).isEmpty();
    }

    @Test
    void movable_leavesOutAPhotoMissingFromTheStore() {
        PhotoId unstored = PhotoId.create();

        assertThat(query().movable(ADMIN, Map.of(unstored, Optional.of(ADDER), ADDERS, Optional.of(ADDER))))
                .containsExactly(ADDERS);
    }

    @Test
    void movable_readsPhotosOnce() {
        query().movable(ADMIN, GALLERY);

        assertThat(photoReads()).isEqualTo(1);
    }

    @Test
    void movable_emptyMap_readsNothing() {
        assertThat(query().movable(ADMIN, Map.of())).isEmpty();

        assertThat(photoReads()).isZero();
    }

    @Test
    void find_answersAnAdminAndTheNaturalistWhoAddedIt() {
        RankPhoto photo = place(ADDERS, ADDER);

        assertThat(query().find(ADMIN, pipevine, ADDERS)).contains(photo);
        assertThat(query().find(NATURALIST, pipevine, ADDERS)).contains(photo);
    }

    @Test
    void find_isEmptyForAnotherNaturalist() {
        place(ADDERS, ANOTHER);

        assertThat(query().find(NATURALIST, pipevine, ADDERS)).isEmpty();
    }

    @Test
    void find_isEmptyForAPhotoWithoutObservation_exceptForAnAdmin() {
        RankPhoto photo = place(NOBODYS, null);

        assertThat(query().find(NATURALIST, pipevine, NOBODYS)).isEmpty();
        assertThat(query().find(ADMIN, pipevine, NOBODYS)).contains(photo);
    }

    @Test
    void find_isEmptyForAnOwnedPhoto_oneNotStored_oneNotThere_andADomainWithoutAKeeper() {
        PhotoId unstored = PhotoId.create();
        place(OWNED, ADDER);
        place(unstored, ADDER);

        assertThat(query().find(ADMIN, pipevine, OWNED)).isEmpty();
        assertThat(query().find(ADMIN, pipevine, unstored)).isEmpty();
        assertThat(query().find(ADMIN, pipevine, ADDERS)).isEmpty();
        assertThat(query().find(ADMIN, new EntityRef(() -> "minerals", pipevine.name()), OWNED)).isEmpty();
    }

    private RankPhotoQuery query() {
        return nte.get(RankPhotoQuery.class);
    }

    private int photoReads() {
        return nte.getNamed(PhotoTestEntitySource.class).reads();
    }

    private RankPhoto place(PhotoId photo, @Nullable NaturalistName addedBy) {
        Instant seen = Instant.parse("2026-05-09T20:00:00Z");
        RankPhoto placed = new RankPhoto(pipevine, photo, seen,
                addedBy == null ? null : new RankPhoto.Sighted(addedBy, seen, null, null));
        plantPhotos.place(placed);
        return placed;
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }
}
