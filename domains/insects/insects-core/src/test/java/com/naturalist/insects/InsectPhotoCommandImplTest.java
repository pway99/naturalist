package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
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

class InsectPhotoCommandImplTest {

    private static final NaturalistName SHARER = NaturalistName.of("photo-sharer");
    private static final Instant OBSERVED_ON = Instant.parse("2026-07-20T09:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectCommand command;
    @Wired
    InsectQuery query;

    @Test
    void share_imageAndObservationReferenceTheSamePhoto() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> shared =
                query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())).toList();
        assertThat(shared).hasSize(1);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = shared.getFirst();
        assertThat(image.parentName()).isEqualTo(species);
        assertThat(image.observationId()).isNotNull();

        OrganismObservation<InsectObservationId, InsectRankName> observation =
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
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;
        PhotoId photo = PhotoId.create();

        command.photos().share(species, photo, SHARER, OBSERVED_ON);
        command.photos().share(species, photo, SHARER, OBSERVED_ON);

        assertThat(query.images().forParentName(species).stream().filter(image -> photo.equals(image.photo())))
                .hasSize(1);
        assertThat(query.observations().forNaturalist(SHARER).stream()).hasSize(1);
    }

    @Test
    void share_unknownRank_refused() {
        InsectSpeciesName unknown = TestInsectsIdentifiers.InsectSpecies.NotFound.name;

        assertThatThrownBy(() -> command.photos().share(unknown, PhotoId.create(), SHARER, OBSERVED_ON))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("InsectPhotoCommandImpl.share.subjectCatalogued")).hasSize(1);
        assertThat(query.images().forParentName(unknown).stream()).isEmpty();
        assertThat(query.observations().forNaturalist(SHARER).stream()).isEmpty();
    }
}
