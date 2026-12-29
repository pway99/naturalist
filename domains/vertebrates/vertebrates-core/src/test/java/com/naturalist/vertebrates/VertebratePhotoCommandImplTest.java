package com.naturalist.vertebrates;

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

class VertebratePhotoCommandImplTest {

    private static final NaturalistName SHARER = NaturalistName.of("photo-sharer");
    private static final NaturalistName OTHER = NaturalistName.of("another-sharer");
    private static final Instant OBSERVED_ON = Instant.parse("2026-07-20T09:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateCommand command;
    @Wired
    VertebrateQuery query;

    @Test
    void share_imageAndObservationReferenceTheSamePhoto() {
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> shared =
                query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())).toList();
        assertThat(shared).hasSize(1);
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image = shared.getFirst();
        assertThat(image.parentName()).isEqualTo(species);
        assertThat(image.observationId()).isNotNull();

        OrganismObservation<VertebrateObservationId, VertebrateRankName> observation =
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
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        assertThat(query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())))
                .hasSize(1);
    }

    @Test
    void share_unknownRank_refused() {
        VertebrateSpeciesName unknown = TestVertebratesIdentifiers.Species.NotFound.name;

        assertThatThrownBy(() -> command.photos().share(unknown, PhotoId.create(), SHARER, OBSERVED_ON))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("VertebratePhotoCommandImpl.share.subjectCatalogued")).hasSize(1);
        assertThat(query.images().forParentName(unknown).stream()).isEmpty();
        assertThat(Pages.stream(100, query.observations()::findPage))
                .noneMatch(observation -> SHARER.equals(observation.observedBy()));
    }

    @Test
    void withdraw_removesTheImageAndItsObservation_photoOnlyFromThatRank() {
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        VertebrateObservationId observation = imagesOf(species, photo).getFirst().observationId();

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(query.observations().getByName(observation)).isEmpty();
    }

    @Test
    void withdraw_twice_noError() {
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        command.photos().withdraw(species, photo, SHARER);
        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(nte.counts().violations("VertebratePhotoCommandImpl.withdraw.photoShared")).hasSize(1);
    }

    @Test
    void withdraw_keepsAnObservationAnotherImageReferences() {
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        VertebrateObservationId observation = imagesOf(species, photo).getFirst().observationId();
        PhotoId other = PhotoId.create();
        command.images().insert(new OrganismImage<>(VertebrateImageId.create(), species, Instant.now(), other, observation));

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo)).isEmpty();
        assertThat(imagesOf(species, other)).hasSize(1);
        assertThat(query.observations().getByName(observation)).isPresent();
    }

    @Test
    void withdraw_leavesACatalogueImageAndAnotherNaturalistsImageOfThePhoto() {
        VertebrateSpeciesName species = TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name;
        PhotoId photo = PhotoId.create();
        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        VertebrateObservationId sharers = imagesOf(species, photo).getFirst().observationId();
        PhotoId theirs = PhotoId.create();
        command.photos().share(species, theirs, OTHER, OBSERVED_ON);
        VertebrateObservationId others = imagesOf(species, theirs).getFirst().observationId();
        command.images().insert(new OrganismImage<>(VertebrateImageId.create(), species, Instant.now(), photo, null));
        command.images().insert(new OrganismImage<>(VertebrateImageId.create(), species, Instant.now(), photo, others));

        command.photos().withdraw(species, photo, SHARER);

        assertThat(imagesOf(species, photo))
                .extracting(OrganismImage::observationId)
                .containsExactlyInAnyOrder(null, others);
        assertThat(query.observations().getByName(sharers)).isEmpty();
        assertThat(query.observations().getByName(others)).isPresent();
    }

    private List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> imagesOf(VertebrateRankName rank, PhotoId photo) {
        return query.images().forParentName(rank).stream().filter(image -> photo.equals(image.photo())).toList();
    }
}
