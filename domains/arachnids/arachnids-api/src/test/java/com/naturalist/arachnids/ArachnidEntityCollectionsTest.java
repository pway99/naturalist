package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.ImageGallery;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidEntityCollectionsTest {

    private static final ArachnidGenusName LATRODECTUS = ArachnidGenusName.of("latrodectus");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void forEntity_answersTheGroup_andNothingForAnInvalidName() {
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image =
                new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(
                        ArachnidImageId.create(), LATRODECTUS, Instant.now(), PhotoId.create(), null);
        ImageGallery gallery = ImageGallery.grouped(Map.of(LATRODECTUS, List.of(image)));

        assertThat(gallery.forEntity(LATRODECTUS).stream()).containsExactly(image);
        assertThat(counts.violations()).isEmpty();

        assertThat(gallery.forEntity(null).isEmpty()).isTrue();
        assertThat(gallery.forEntity(ArachnidGenusName.of("Not Kebab")).isEmpty()).isTrue();
        assertThat(counts.violationsUnder("ImageGallery.forEntity.name")).hasSize(2);
    }
}
