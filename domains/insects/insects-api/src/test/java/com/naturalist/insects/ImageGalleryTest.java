package com.naturalist.insects;

import com.naturalist.observation.OrganismImage;

import com.naturalist.insects.InsectEntityCollections.ImageCollection;
import com.naturalist.insects.InsectEntityCollections.ImageGallery;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ImageGalleryTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final InsectSpeciesName SPECIES_A = InsectSpeciesName.of("species-a");
    private static final InsectSpeciesName SPECIES_B = InsectSpeciesName.of("species-b");
    private static final InsectGenusName GENUS_C = InsectGenusName.of("genus-c");
    private static final InsectOrderName ORDER_X = InsectOrderName.of("order-x");

    private static OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image(InsectRankName parent) {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                parent,
                Instant.now(),
                PhotoId.create(),
                null);
    }

    @Test
    void ofGroupsByParentName() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imgA1 = image(SPECIES_A);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imgA2 = image(SPECIES_A);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imgB1 = image(SPECIES_B);

        ImageGallery gallery = ImageGallery.of(List.of(imgA1, imgA2, imgB1));

        assertThat(gallery.forEntity(SPECIES_A).stream().toList())
                .containsExactlyInAnyOrder(imgA1, imgA2);
        assertThat(gallery.forEntity(SPECIES_B).stream().toList())
                .containsExactly(imgB1);
        assertThat(gallery.size()).isEqualTo(3);
    }

    @Test
    void groupedUsesProvidedMapping() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imgA1 = image(SPECIES_A);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imgB1 = image(SPECIES_B);

        ImageGallery gallery = ImageGallery.grouped(
                Map.of(ORDER_X, List.of(imgA1, imgB1)));

        assertThat(gallery.forEntity(ORDER_X).stream().toList())
                .containsExactlyInAnyOrder(imgA1, imgB1);
        assertThat(gallery.forEntity(SPECIES_A).isEmpty()).isTrue();
        assertThat(gallery.size()).isEqualTo(2);
    }

    @Test
    void forEntityReturnsEmptyForUnknownKey() {
        ImageGallery gallery = ImageGallery.of(List.of(image(SPECIES_A)));

        ImageCollection result = gallery.forEntity(SPECIES_B);

        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void forEntityWithNullKeyReturnsEmptyWithoutThrowing() {
        ImageGallery gallery = ImageGallery.of(List.of(image(SPECIES_A)));

        ImageCollection result = gallery.forEntity(null);

        assertThat(result.isEmpty()).isTrue();
        assertThat(counts.violationsUnder("ImageGallery.forEntity.name")).extracting(ObserverCount::level)
                .containsExactly("warn");
    }

    @Test
    void of_leavesOutAnImageWithoutAValidParent_andCountsIt() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> kept = image(SPECIES_A);

        ImageGallery gallery = ImageGallery.of(
                Arrays.asList(kept, image(null), image(InsectSpeciesName.of("Not Kebab")), null));

        assertThat(gallery.stream()).containsExactly(kept);
        assertThat(gallery.forEntity(SPECIES_A).stream()).containsExactly(kept);
        assertThat(counts.violationsUnder("ImageGallery.of.image")).hasSize(3);
    }

    @Test
    void of_keepsAnImageThatIsWrongElsewhere() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> undated =
                new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                        InsectImageId.create(), SPECIES_A, null, PhotoId.create(), null);

        assertThat(ImageGallery.of(List.of(undated)).forEntity(SPECIES_A).stream()).containsExactly(undated);
    }

    @Test
    void of_noCollection_isEmptyAndCounted() {
        assertThat(ImageGallery.of(null).isEmpty()).isTrue();
        assertThat(counts.violationsUnder("ImageGallery.of.images")).hasSize(1);
    }

    @Test
    void emptyGallery() {
        ImageGallery gallery = ImageGallery.empty();

        assertThat(gallery.isEmpty()).isTrue();
        assertThat(gallery.size()).isEqualTo(0);
        assertThat(gallery.forEntity(SPECIES_A).isEmpty()).isTrue();
    }

    @Test
    void hasKeyReflectsContent() {
        ImageGallery gallery = ImageGallery.of(List.of(image(GENUS_C)));

        assertThat(gallery.hasKey(GENUS_C)).isTrue();
        assertThat(gallery.hasKey(SPECIES_A)).isFalse();
        assertThat(gallery.hasKey(null)).isFalse();
    }

    @Test
    void streamReturnsAllElementsFlat() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> img1 = image(SPECIES_A);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> img2 = image(SPECIES_B);

        ImageGallery gallery = ImageGallery.of(List.of(img1, img2));

        assertThat(gallery.stream().toList())
                .containsExactlyInAnyOrder(img1, img2);
    }
}
