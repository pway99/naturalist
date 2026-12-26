package com.naturalist.insects;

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

class InsectRankPhotoKeeperTest {

    private static final NaturalistName OBSERVER_NAME = NaturalistName.of("patrick-way");
    private static final Instant ADDED_ON = Instant.parse("2026-05-09T23:38:37Z");
    private static final RankPhoto.Sighted SIGHTED = new RankPhoto.Sighted(
            NaturalistName.of("photo-mover"), Instant.parse("2026-07-20T09:00:00Z"), "front yard", "Rose Marie");

    private static final InsectSpeciesName SOLO_NAME =
            InsectSpeciesName.of("lygaeus-kalmii");
    private static final InsectSpeciesName BARE_NAME =
            TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;
    private static final InsectSpeciesName UNKNOWN_NAME =
            TestInsectsIdentifiers.InsectSpecies.NotFound.name;
    private static final EntityRef SOLO = ref(SOLO_NAME);
    private static final PhotoId SOLO_PHOTO = photoId("019b2a00-1002-7000-8000-000000001002");
    private static final PhotoId BARE_PHOTO = photoId("019b2a00-0003-7000-8000-000000000003");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectRankPhotoKeeper keeper;
    @Wired
    InsectRemoveRankPhotoTransaction removeTransaction;
    @Wired
    InsectCommand command;
    @Wired
    InsectQuery query;

    @Test
    void remove_keepsAnObservationAnotherPhotoIsUnder() {
        PhotoId second = PhotoId.create();
        command.images().insert(new OrganismImage<>(InsectImageId.create(), SOLO_NAME, ADDED_ON, second,
                imagesOf(SOLO_NAME, SOLO_PHOTO).getFirst().observationId()));

        remove(SOLO, second);

        assertThat(photoOn(SOLO, second)).isEmpty();
        assertThat(photoOn(SOLO, SOLO_PHOTO)).get()
                .extracting(photo -> photo.sighted().notes())
                .isEqualTo("Buckwheat");
    }

    @Test
    void remove_takesAnObservationNothingElseIsUnder() {
        InsectObservationId observation = imagesOf(SOLO_NAME, SOLO_PHOTO).getFirst().observationId();

        remove(SOLO, SOLO_PHOTO);

        assertThat(imagesOf(SOLO_NAME, SOLO_PHOTO)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    @Test
    void remove_photoWithoutObservation() {
        int observations = query.observations().forNaturalist(OBSERVER_NAME).stream().toList().size();

        remove(ref(BARE_NAME), BARE_PHOTO);

        assertThat(imagesOf(BARE_NAME, BARE_PHOTO)).isEmpty();
        assertThat(query.observations().forNaturalist(OBSERVER_NAME).stream()).hasSize(observations);
    }

    @Test
    void remove_photoTwiceOnTheRank_takesBothImagesAndTheirObservation() {
        InsectObservationId observation = imagesOf(SOLO_NAME, SOLO_PHOTO).getFirst().observationId();
        command.images().insert(new OrganismImage<>(
                InsectImageId.create(), SOLO_NAME, ADDED_ON, SOLO_PHOTO, observation));

        remove(SOLO, SOLO_PHOTO);

        assertThat(imagesOf(SOLO_NAME, SOLO_PHOTO)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    /** Two moves of one photo sent at once each remove what they found. */
    @Test
    void remove_ofWhatIsGoneAlready_isQuiet() {
        FoundRankPhoto<RemovedPhoto<InsectImageId, InsectObservationId, InsectRankName>> found = found(SOLO, SOLO_PHOTO);
        keeper.remove(found);

        keeper.remove(found);

        assertThat(keeper.find(Set.of(SOLO), SOLO_PHOTO)).isEmpty();
    }

    @Test
    void keep_withSighted_makesItsOwnObservation() {
        PhotoId photo = PhotoId.create();
        InsectObservationId others = imagesOf(SOLO_NAME, SOLO_PHOTO).getFirst().observationId();
        RankPhoto moved = new RankPhoto(SOLO, photo, ADDED_ON, SIGHTED);

        keeper.keep(moved);

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image =
                imagesOf(SOLO_NAME, photo).getFirst();
        assertThat(image.dateAdded()).isEqualTo(ADDED_ON);
        assertThat(image.observationId()).isNotNull().isNotEqualTo(others);
        OrganismObservation<InsectObservationId, InsectRankName> observation =
                query.observations().getByName(image.observationId()).orElseThrow();
        assertThat(observation.observedBy()).isEqualTo(SIGHTED.observedBy());
        assertThat(observation.observedOn()).isEqualTo(SIGHTED.observedOn());
        assertThat(observation.location()).isEqualTo("front yard");
        assertThat(observation.notes()).isEqualTo("Rose Marie");
        assertThat(observation.area()).isNull();
        assertThat(observation.identification()).isNull();
        assertThat(photoOn(SOLO, photo)).contains(moved);
    }

    @Test
    void keep_withoutSighted_makesNoObservation() {
        PhotoId photo = PhotoId.create();
        RankPhoto moved = new RankPhoto(SOLO, photo, ADDED_ON, null);

        keeper.keep(moved);

        assertThat(imagesOf(SOLO_NAME, photo))
                .singleElement()
                .extracting(OrganismImage::observationId)
                .isNull();
        assertThat(photoOn(SOLO, photo)).contains(moved);
    }

    @Test
    void keep_photoAlreadyThere_isLeftAsItIs() {
        InsectObservationId observation = imagesOf(SOLO_NAME, SOLO_PHOTO).getFirst().observationId();

        keeper.keep(new RankPhoto(SOLO, SOLO_PHOTO, ADDED_ON, SIGHTED));

        assertThat(imagesOf(SOLO_NAME, SOLO_PHOTO))
                .singleElement()
                .extracting(OrganismImage::observationId)
                .isEqualTo(observation);
        assertThat(query.observations().forNaturalist(SIGHTED.observedBy()).stream()).isEmpty();
        assertThat(nte.counts().violations("InsectRankPhotoKeeper.keep.photoNotYetOnRank"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("info");
    }

    @Test
    void holds_onlyARankTheCatalogueHas() {
        assertThat(keeper.holds(ref(UNKNOWN_NAME))).isFalse();
        assertThat(keeper.holds(SOLO)).isTrue();
    }

    @Test
    void find_onTwoRanks_answersEachThatHasIt_inOneRead() {
        assertThat(keeper.find(Set.of(SOLO, ref(BARE_NAME)), SOLO_PHOTO)).extracting(FoundRankPhoto::subject)
                .containsExactly(SOLO);

        keeper.keep(new RankPhoto(ref(BARE_NAME), SOLO_PHOTO, ADDED_ON, SIGHTED));

        assertThat(keeper.find(Set.of(SOLO, ref(BARE_NAME)), SOLO_PHOTO)).extracting(FoundRankPhoto::photo)
                .doesNotContainNull()
                .extracting(RankPhoto::subject)
                .containsExactlyInAnyOrder(SOLO, ref(BARE_NAME));
    }

    @Test
    void removeTransaction_refusesNothingToRemove() {
        assertThatThrownBy(() -> removeTransaction.doExecute(null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void subjectOfAnotherDomain_isRefused() {
        EntityRef elsewhere = new EntityRef(() -> "another-domain", SOLO_NAME);

        RemovedPhoto<InsectImageId, InsectObservationId, InsectRankName> rows = found(SOLO, SOLO_PHOTO).rows();
        assertThatThrownBy(() -> keeper.remove(new FoundRankPhoto<>(elsewhere, null, rows)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("InsectRankPhotoKeeper.remove.insectDomain")).hasSize(1);
        assertThat(imagesOf(SOLO_NAME, SOLO_PHOTO)).hasSize(1);
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }

    private Optional<RankPhoto> photoOn(EntityRef rank, PhotoId photo) {
        return keeper.find(Set.of(rank), photo).stream().map(FoundRankPhoto::photo).filter(Objects::nonNull).findFirst();
    }

    private FoundRankPhoto<RemovedPhoto<InsectImageId, InsectObservationId, InsectRankName>> found(EntityRef rank, PhotoId photo) {
        return keeper.find(Set.of(rank), photo).getFirst();
    }

    private void remove(EntityRef rank, PhotoId photo) {
        keeper.remove(found(rank, photo));
    }

    private static EntityRef ref(InsectSpeciesName name) {
        return new EntityRef(new InsectsDomain(), name);
    }

    private List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> imagesOf(
            InsectRankName rank, PhotoId photo) {
        return query.images().forParentName(rank).stream().filter(image -> photo.equals(image.photo())).toList();
    }
}
