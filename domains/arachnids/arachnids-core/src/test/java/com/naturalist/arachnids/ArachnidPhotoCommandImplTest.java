package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Pages;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArachnidPhotoCommandImplTest {

    private static final NaturalistName SHARER = NaturalistName.of("photo-sharer");
    private static final NaturalistName OTHER = NaturalistName.of("another-sharer");
    private static final Instant OBSERVED_ON = Instant.parse("2026-07-20T09:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidCommand command;
    @Wired
    ArachnidQuery query;

    @Test
    void share_imageAndObservationReferenceTheSamePhoto() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> shared =
                query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())).toList();
        assertThat(shared).hasSize(1);
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = shared.getFirst();
        assertThat(image.parentName()).isEqualTo(species);
        assertThat(image.observationId()).isNotNull();

        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation =
                query.observations().getByName(image.observationId()).orElseThrow();
        assertThat(observation.observedBy()).isEqualTo(SHARER);
        assertThat(observation.subject()).isEqualTo(species);
        assertThat(observation.observedOn()).isEqualTo(OBSERVED_ON);
        assertThat(observation.notes()).isNull();
        assertThat(observation.location()).isNull();
        assertThat(observation.area()).isNull();
        assertThat(observation.identification()).isNull();
    }

    @Test
    void share_samePhotoTwice_oneImage() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        assertThat(query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())))
                .hasSize(1);
    }

    @Test
    void share_unknownRank_refused() {
        ArachnidSpeciesName unknown = TestArachnidsIdentifiers.Species.NotFound.name;

        assertThatThrownBy(() -> command.photos().share(unknown, PhotoId.create(), SHARER, OBSERVED_ON))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("ArachnidPhotoCommandImpl.share.subjectCatalogued")).hasSize(1);
        assertThat(query.images().forParentName(unknown).stream()).isEmpty();
        assertThat(Pages.stream(100, query.observations()::findPage))
                .noneMatch(observation -> SHARER.equals(observation.observedBy()));
    }

    @Test
    void withdraw_removesTheImageAndItsObservation_photoOnlyFromThatRank() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        ArachnidObservationId observation = imagesOf(species, photo).getFirst().observationId();

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    @Test
    void withdraw_twice_noError() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        command.photos().withdraw(species, photo, SHARER);
        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(nte.counts().violations("ArachnidPhotoCommandImpl.withdraw.photoShared")).hasSize(1);
    }

    @Test
    void withdraw_keepsAnObservationAnotherImageReferences() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        ArachnidObservationId observation = imagesOf(species, photo).getFirst().observationId();
        PhotoId other = PhotoId.create();
        command.images().insert(new OrganismImage<>(ArachnidImageId.create(), species, Instant.now(), other, observation));

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(imagesOf(species, other)).hasSize(1);
        assertThat(query.observations().getByName(observation)).isPresent();
    }

    @Test
    void withdraw_leavesACatalogueImageAndAnotherNaturalistsImageOfThePhoto() {
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        ArachnidObservationId sharers = imagesOf(species, photo).getFirst().observationId();
        PhotoId theirs = PhotoId.create();
        command.photos().share(species, theirs, OTHER, OBSERVED_ON);
        ArachnidObservationId others = imagesOf(species, theirs).getFirst().observationId();
        command.images().insert(new OrganismImage<>(ArachnidImageId.create(), species, Instant.now(), photo, null));
        command.images().insert(new OrganismImage<>(ArachnidImageId.create(), species, Instant.now(), photo, others));

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo))
                .extracting(OrganismImage::observationId)
                .containsExactlyInAnyOrder(null, others);
        assertThat(query.observations().getByName(sharers)).isEmpty();
        assertThat(query.observations().getByName(others)).isPresent();
    }

    private List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> imagesOf(ArachnidRankName rank, PhotoId photo) {
        return query.images().forParentName(rank).stream().filter(image -> photo.equals(image.photo())).toList();
    }
}
