package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code vertebrates/vertebrate-images.json} seeds no rows: a sighting or photo is a naturalist's own, and inventing one would put it on
 * the public site. So this does not extend the generic {@code TestEntitySourceTest}, whose checks require a filled
 * catalogue, and covers the source by inserting.
 */
class VertebrateImageTestEntitySourceTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anInsertedOneIsRetrievable() {
        VertebrateImageTestEntitySource source = nte.getNamed(VertebrateImageTestEntitySource.class);
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> inserted =
                VertebrateTestOnlyPhotos.images().getFirst();

        source.insert(inserted);

        assertThat(source.getByName(inserted.id())).contains(inserted);
    }

    @Test
    void oneOfARankTheCatalogueLacksIsRefused() {
        VertebrateImageTestEntitySource source = nte.getNamed(VertebrateImageTestEntitySource.class);
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> unknown = new OrganismImage<>(
                VertebrateImageId.create(), TestVertebratesIdentifiers.Species.NotFound.name,
                Instant.parse("2026-07-01T00:00:00Z"), PhotoId.create(), null);

        assertThatThrownBy(() -> source.insert(unknown)).isInstanceOf(ForeignKeyConstraintException.class);
    }
}
