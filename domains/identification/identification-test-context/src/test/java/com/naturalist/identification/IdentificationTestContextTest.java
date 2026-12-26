package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantSpeciesName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdentificationTestContextTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void rankDescriptionWriter_writesOverTheSharedLanguageModelMock() {
        RankDescription described = IdentificationTestContext.create(nte).rankDescriptionWriter()
                .describe("Quercus", "botanist", null, null);

        assertThat(described.fallback()).isFalse();
        assertThat(described.description().preschool()).contains("Quercus");
    }

    /** photos.json's catalogue pipevine moves through the real command and query, and the mock keepers show it. */
    @Test
    void rankPhotos_moveOverTheTestDatabasesPhotosAndTheMockKeepers() {
        IdentificationTestContext identification = IdentificationTestContext.create(nte, new ImageStoreMock());
        RankPhotoKeeperMock plants = identification.plantPhotos();
        EntityRef pipevine = new EntityRef(plants.domain(), PlantSpeciesName.of("aristolochia-californica"));
        EntityRef sunflower = new EntityRef(plants.domain(), PlantSpeciesName.of("helianthus-annuus"));
        PhotoId photo = PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003"));
        RankPhotoMover admin = new RankPhotoMover(true, null);
        plants.place(new RankPhoto(pipevine, photo, Instant.parse("2026-05-09T23:38:37Z"), null)).catalogue(sunflower);

        assertThat(identification.rankPhotoQuery().movable(admin, Map.of(photo, Optional.empty())))
                .containsExactly(photo);
        assertThat(identification.rankPhotoCommand().reidentify(admin, pipevine, photo,
                new RankPhotoTarget.Organism(sunflower), found -> null)).isEqualTo(sunflower);

        assertThat(plants.photosOn(pipevine)).isEmpty();
        assertThat(plants.photosOn(sunflower)).hasSize(1);
        assertThat(identification.insectPhotos().kept()).isEmpty();
        assertThat(identification.arachnidPhotos().kept()).isEmpty();
    }

    /** Polistes aurifer in the EOL slice routes to the insects' receiver; the insects' keeper then holds its rank. */
    @Test
    void rankPhotos_moveToAnEolPage_landsOnTheReceiversRank_andForgetEmptiesTheMocks() {
        IdentificationTestContext identification = IdentificationTestContext.create(nte, new ImageStoreMock());
        RankPhotoKeeperMock plants = identification.plantPhotos();
        EntityRef pipevine = new EntityRef(plants.domain(), PlantSpeciesName.of("aristolochia-californica"));
        PhotoId photo = PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003"));
        plants.place(new RankPhoto(pipevine, photo, Instant.parse("2026-05-09T23:38:37Z"), null));

        EntityRef landed = identification.rankPhotoCommand().reidentify(new RankPhotoMover(true, null), pipevine, photo,
                new RankPhotoTarget.Page(CorrectionLinks.parse("985049")), found -> null);

        assertThat(landed).isEqualTo(identification.insectReceiver().ref());
        assertThat(identification.insectReceiver().pages()).hasSize(1);
        assertThat(identification.insectPhotos().photosOn(landed)).hasSize(1);

        identification.forget();

        assertThat(identification.insectReceiver().pages()).isEmpty();
        assertThat(identification.insectPhotos().photosOn(landed)).isEmpty();
    }
}
