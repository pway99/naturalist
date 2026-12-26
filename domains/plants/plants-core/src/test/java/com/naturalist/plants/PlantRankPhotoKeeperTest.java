package com.naturalist.plants;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.FoundRankPhoto;
import com.naturalist.identification.RankPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.RemovedPhoto;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.context.Wired;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlantRankPhotoKeeperTest {

    private static final NaturalistName OBSERVER_NAME = NaturalistName.of("patrick-way");
    private static final Instant ADDED_ON = Instant.parse("2026-05-09T23:38:37Z");
    private static final RankPhoto.Sighted SIGHTED = new RankPhoto.Sighted(
            NaturalistName.of("photo-mover"), Instant.parse("2026-07-20T09:00:00Z"), "front yard", "Rose Marie");

    private static final PlantSpeciesName PIPEVINE_NAME =
            TestPlantsIdentifiers.Plants.CaliforniaPipevine.name;
    private static final PlantSpeciesName UNKNOWN_NAME =
            TestPlantsIdentifiers.Plants.NotFound.name;
    private static final EntityRef PIPEVINE = ref(PIPEVINE_NAME);
    private static final EntityRef HELIANTHUS =
            new EntityRef(new PlantsDomain(), PlantGenusName.of("helianthus"));
    private static final PhotoId WIDE_C072_PHOTO = photoId("019b2a00-2002-7000-8000-000000002002");
    private static final PhotoId HELIANTHUS_PHOTO = photoId("019b2a00-2003-7000-8000-000000002003");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantRankPhotoKeeper keeper;
    @Wired
    PlantRemoveRankPhotoTransaction removeTransaction;
    @Wired
    PlantCommand command;
    @Wired
    PlantQuery query;

    private static final PhotoId SOLO_PHOTO = PhotoId.create();

    @BeforeEach
    void keepASoloPhoto() {
        keeper.keep(new RankPhoto(PIPEVINE, SOLO_PHOTO, ADDED_ON, new RankPhoto.Sighted(
                OBSERVER_NAME, ADDED_ON, null, null)));
    }

    @Test
    void remove_keepsAnObservationAnotherPhotoIsUnder() {
        PhotoId second = PhotoId.create();
        command.images().insert(new OrganismImage<>(PlantImageId.create(), PIPEVINE_NAME, ADDED_ON, second,
                imagesOf(PIPEVINE_NAME, WIDE_C072_PHOTO).getFirst().observationId()));

        remove(PIPEVINE, WIDE_C072_PHOTO);

        assertThat(photoOn(PIPEVINE, WIDE_C072_PHOTO)).isEmpty();
        assertThat(photoOn(PIPEVINE, second)).get()
                .extracting(photo -> photo.sighted().notes())
                .isEqualTo("pipevine in flower on the east trellis");
    }

    @Test
    void remove_takesAnObservationNothingElseIsUnder() {
        PlantObservationId observation = imagesOf(PIPEVINE_NAME, SOLO_PHOTO).getFirst().observationId();

        remove(PIPEVINE, SOLO_PHOTO);

        assertThat(imagesOf(PIPEVINE_NAME, SOLO_PHOTO)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    @Test
    void remove_photoWithoutObservation() {
        int observations = query.observations().forNaturalist(OBSERVER_NAME).stream().toList().size();

        remove(HELIANTHUS, HELIANTHUS_PHOTO);

        assertThat(imagesOf(PlantGenusName.of("helianthus"), HELIANTHUS_PHOTO)).isEmpty();
        assertThat(query.observations().forNaturalist(OBSERVER_NAME).stream()).hasSize(observations);
    }

    @Test
    void remove_photoTwiceOnTheRank_takesBothImagesAndTheirObservation() {
        PlantObservationId observation = imagesOf(PIPEVINE_NAME, SOLO_PHOTO).getFirst().observationId();
        command.images().insert(new OrganismImage<>(
                PlantImageId.create(), PIPEVINE_NAME, ADDED_ON, SOLO_PHOTO, observation));

        remove(PIPEVINE, SOLO_PHOTO);

        assertThat(imagesOf(PIPEVINE_NAME, SOLO_PHOTO)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    /** Two moves of one photo sent at once each remove what they found. */
    @Test
    void remove_ofWhatIsGoneAlready_isQuiet() {
        FoundRankPhoto<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>> found = found(PIPEVINE, SOLO_PHOTO);
        keeper.remove(found);

        keeper.remove(found);

        assertThat(keeper.find(Set.of(PIPEVINE), SOLO_PHOTO)).isEmpty();
    }

    @Test
    void keep_withSighted_makesItsOwnObservation() {
        PhotoId photo = PhotoId.create();
        PlantObservationId others = imagesOf(PIPEVINE_NAME, SOLO_PHOTO).getFirst().observationId();
        RankPhoto moved = new RankPhoto(PIPEVINE, photo, ADDED_ON, SIGHTED);

        keeper.keep(moved);

        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image =
                imagesOf(PIPEVINE_NAME, photo).getFirst();
        assertThat(image.dateAdded()).isEqualTo(ADDED_ON);
        assertThat(image.observationId()).isNotNull().isNotEqualTo(others);
        OrganismObservation<PlantObservationId, PlantRankName> observation =
                query.observations().getByName(image.observationId()).orElseThrow();
        assertThat(observation.observedBy()).isEqualTo(SIGHTED.observedBy());
        assertThat(observation.observedOn()).isEqualTo(SIGHTED.observedOn());
        assertThat(observation.location()).isEqualTo("front yard");
        assertThat(observation.notes()).isEqualTo("Rose Marie");
        assertThat(observation.area()).isNull();
        assertThat(observation.identification()).isNull();
        assertThat(photoOn(PIPEVINE, photo)).contains(moved);
    }

    @Test
    void keep_withoutSighted_makesNoObservation() {
        PhotoId photo = PhotoId.create();
        RankPhoto moved = new RankPhoto(PIPEVINE, photo, ADDED_ON, null);

        keeper.keep(moved);

        assertThat(imagesOf(PIPEVINE_NAME, photo))
                .singleElement()
                .extracting(OrganismImage::observationId)
                .isNull();
        assertThat(photoOn(PIPEVINE, photo)).contains(moved);
    }

    @Test
    void keep_photoAlreadyThere_isLeftAsItIs() {
        PlantObservationId observation = imagesOf(PIPEVINE_NAME, SOLO_PHOTO).getFirst().observationId();

        keeper.keep(new RankPhoto(PIPEVINE, SOLO_PHOTO, ADDED_ON, SIGHTED));

        assertThat(imagesOf(PIPEVINE_NAME, SOLO_PHOTO))
                .singleElement()
                .extracting(OrganismImage::observationId)
                .isEqualTo(observation);
        assertThat(query.observations().forNaturalist(SIGHTED.observedBy()).stream()).isEmpty();
        assertThat(nte.counts().violations("PlantRankPhotoKeeper.keep.photoNotYetOnRank"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("info");
    }

    /** Nobody can say who added it; it is not answered as a photo without an observation, which an admin may move. */
    @Test
    void find_photoWhoseObservationIsMissing_isFoundWithoutThePhoto() {
        PhotoId photo = PhotoId.create();
        command.images().insert(new OrganismImage<>(
                PlantImageId.create(), PIPEVINE_NAME, ADDED_ON, photo, PlantObservationId.create()));

        assertThat(keeper.find(Set.of(PIPEVINE), photo)).as("there to be taken off, not to be moved")
                .singleElement()
                .extracting(FoundRankPhoto::photo)
                .isNull();

        assertThat(nte.counts().violations("PlantRankPhotoKeeper.find.observationFound"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");

        remove(PIPEVINE, photo);

        assertThat(keeper.find(Set.of(PIPEVINE), photo)).isEmpty();
    }

    @Test
    void holds_onlyARankTheCatalogueHas() {
        assertThat(keeper.holds(ref(UNKNOWN_NAME))).isFalse();
        assertThat(keeper.holds(PIPEVINE)).isTrue();
    }

    @Test
    void find_onTwoRanks_answersEachThatHasIt_inOneRead() {
        assertThat(keeper.find(Set.of(PIPEVINE, HELIANTHUS), SOLO_PHOTO)).extracting(FoundRankPhoto::subject)
                .containsExactly(PIPEVINE);

        keeper.keep(new RankPhoto(HELIANTHUS, SOLO_PHOTO, ADDED_ON, SIGHTED));

        assertThat(keeper.find(Set.of(PIPEVINE, HELIANTHUS), SOLO_PHOTO)).extracting(FoundRankPhoto::photo)
                .doesNotContainNull()
                .extracting(RankPhoto::subject)
                .containsExactlyInAnyOrder(PIPEVINE, HELIANTHUS);
    }

    @Test
    void removeTransaction_refusesNothingToRemove() {
        assertThatThrownBy(() -> removeTransaction.doExecute(null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void subjectOfAnotherDomain_isRefused() {
        EntityRef elsewhere = new EntityRef(() -> "another-domain", PIPEVINE_NAME);

        RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName> rows = found(PIPEVINE, SOLO_PHOTO).rows();
        assertThatThrownBy(() -> keeper.remove(new FoundRankPhoto<>(elsewhere, null, rows)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("PlantRankPhotoKeeper.remove.plantDomain")).hasSize(1);
        assertThat(imagesOf(PIPEVINE_NAME, SOLO_PHOTO)).hasSize(1);
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }

    private Optional<RankPhoto> photoOn(EntityRef rank, PhotoId photo) {
        return keeper.find(Set.of(rank), photo).stream().map(FoundRankPhoto::photo).filter(Objects::nonNull).findFirst();
    }

    private FoundRankPhoto<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>> found(EntityRef rank, PhotoId photo) {
        return keeper.find(Set.of(rank), photo).getFirst();
    }

    private void remove(EntityRef rank, PhotoId photo) {
        keeper.remove(found(rank, photo));
    }

    private static EntityRef ref(PlantSpeciesName name) {
        return new EntityRef(new PlantsDomain(), name);
    }

    private List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> imagesOf(
            PlantRankName rank, PhotoId photo) {
        return query.images().forParentName(rank).stream().filter(image -> photo.equals(image.photo())).toList();
    }
}
