package com.naturalist.identification;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoTestEntitySource;
import com.naturalist.plants.PlantImageId;
import com.naturalist.plants.PlantObservationId;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.test.observability.ObserverCount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** Which of a page's photos its viewer may move, by the real {@link RankPhotoQuery} over the photos of photos.json. */
class MovableRankPhotosTest {

    private static final NaturalistName ADDER = NaturalistName.of("patrick-way");
    private static final NaturalistName ANOTHER = NaturalistName.of("delia-durrell");
    private static final PlantRankName PIPEVINE = PlantSpeciesName.of("aristolochia-californica");
    private static final Instant SEEN = Instant.parse("2026-05-09T20:00:00Z");

    /** Catalogue photos, which no naturalist owns. */
    private static final PhotoId ADDERS = photoId("019b2a00-0003-7000-8000-000000000003");
    private static final PhotoId ANOTHERS = photoId("019b2a00-2001-7000-8000-000000002001");
    private static final PhotoId NOBODYS = photoId("019b2a00-2002-7000-8000-000000002002");

    private final OrganismObservation<PlantObservationId, PlantRankName> addersSighting = seenBy(ADDER);
    private final OrganismObservation<PlantObservationId, PlantRankName> anothersSighting = seenBy(ANOTHER);
    private final List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> page = List.of(
            image(ADDERS, addersSighting.id()), image(ANOTHERS, anothersSighting.id()), image(NOBODYS, null));

    /** The ids of each read of the page's observations. */
    private final List<Set<PlantObservationId>> reads = new ArrayList<>();

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @BeforeEach
    void handOverTheKeeper() {
        nte.context(IdentificationTestContextInternal.class).keepers(List.of(RankPhotoKeeperMock.plants()));
    }

    @Test
    void admin_everyCataloguePhoto_inOneReadEach() {
        assertThat(among(true, null, addersSighting, anothersSighting))
                .containsExactlyInAnyOrder(ADDERS, ANOTHERS, NOBODYS);

        assertThat(reads).containsExactly(Set.of(addersSighting.id(), anothersSighting.id()));
        assertThat(photoReads()).isEqualTo(1);
    }

    @Test
    void naturalist_onlyTheOnesTheyAdded() {
        assertThat(among(false, ADDER, addersSighting, anothersSighting)).containsExactly(ADDERS);
    }

    @Test
    void visitor_readsNothing() {
        assertThat(among(false, null, addersSighting, anothersSighting)).isEmpty();

        assertThat(reads).isEmpty();
        assertThat(photoReads()).isZero();
    }

    @Test
    void photosWithoutObservations_readNoObservations() {
        assertThat(movable().among(List.of(image(NOBODYS, null)), true, null, this::unreadable))
                .containsExactly(NOBODYS);
    }

    /** Offered as nobody's, an admin could move it and lose who added it. */
    @Test
    void imageWhoseObservationIsMissingOrInvalid_isLeftOutAndCounted() {
        OrganismObservation<PlantObservationId, PlantRankName> invalid = new OrganismObservation<>(
                anothersSighting.id(), null, PIPEVINE, SEEN, null, null, null, null);

        assertThat(among(true, null, invalid)).containsExactly(NOBODYS);

        assertThat(nte.counts().violations("MovableRankPhotos.among.sightingRead"))
                .hasSize(2)
                .extracting(ObserverCount::level)
                .containsOnly("warn");
    }

    @Test
    void observationsThatCannotBeRead_leaveNoneMovable_andAreCountedOnce() {
        assertThat(movable().among(page, true, null, this::unreadable)).isEmpty();

        assertThat(nte.counts().all())
                .filteredOn(count -> "swallowed".equals(count.handling()))
                .extracting(ObserverCount::name, ObserverCount::exception)
                .containsExactly(tuple("MovableRankPhotos.among.movablePhotosRead", "IllegalStateException"));
    }

    /** One photo under two sightings by different naturalists: neither may move it, an admin may. */
    @Test
    void photoTwoNaturalistsAdded_onlyAnAdminMoves() {
        List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> twice = List.of(
                image(ADDERS, addersSighting.id()), image(ADDERS, anothersSighting.id()));

        assertThat(movable().among(twice, false, ADDER, ids -> Stream.of(addersSighting, anothersSighting))).isEmpty();
        assertThat(movable().among(twice, true, null, ids -> Stream.of(addersSighting, anothersSighting)))
                .containsExactly(ADDERS);
    }

    @Test
    void invalidNaturalist_movesNothing() {
        assertThat(among(true, NaturalistName.of("Not A Slug"), addersSighting, anothersSighting)).isEmpty();

        assertThat(reads).isEmpty();
    }

    @SafeVarargs
    private Set<PhotoId> among(boolean admin, @Nullable NaturalistName naturalist,
                               OrganismObservation<PlantObservationId, PlantRankName>... stored) {
        return movable().among(page, admin, naturalist, ids -> {
            reads.add(ids);
            return Stream.of(stored);
        });
    }

    private Stream<OrganismObservation<PlantObservationId, PlantRankName>> unreadable(Set<PlantObservationId> ids) {
        throw new IllegalStateException("the observations cannot be read");
    }

    private MovableRankPhotos movable() {
        return new MovableRankPhotos(nte.get(RankPhotoQuery.class));
    }

    private int photoReads() {
        return nte.getNamed(PhotoTestEntitySource.class).reads();
    }

    private static OrganismObservation<PlantObservationId, PlantRankName> seenBy(NaturalistName naturalist) {
        return new OrganismObservation<>(PlantObservationId.create(), naturalist, PIPEVINE, SEEN, null, null, null,
                null);
    }

    private static OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image(
            PhotoId photo, @Nullable PlantObservationId sighting) {
        return new OrganismImage<>(PlantImageId.create(), PIPEVINE, SEEN, photo, sighting);
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }
}
