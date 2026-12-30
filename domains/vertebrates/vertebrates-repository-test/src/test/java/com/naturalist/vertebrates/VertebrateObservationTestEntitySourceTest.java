package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code vertebrates/field-observations.json} seeds no rows: a sighting or photo is a naturalist's own, and inventing one would put it on
 * the public site. So this does not extend the generic {@code TestEntitySourceTest}, whose checks require a filled
 * catalogue, and covers the source by inserting.
 */
class VertebrateObservationTestEntitySourceTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anInsertedOneIsRetrievable() {
        VertebrateObservationTestEntitySource source = nte.getNamed(VertebrateObservationTestEntitySource.class);
        OrganismObservation<VertebrateObservationId, VertebrateRankName> inserted =
                VertebrateTestOnlyPhotos.observations().getFirst();

        source.insert(inserted);

        assertThat(source.getByName(inserted.id())).contains(inserted);
    }

    @Test
    void oneOfARankTheCatalogueLacksIsRefused() {
        VertebrateObservationTestEntitySource source = nte.getNamed(VertebrateObservationTestEntitySource.class);
        OrganismObservation<VertebrateObservationId, VertebrateRankName> unknown = new OrganismObservation<>(
                VertebrateObservationId.create(), NaturalistName.of("test-observer"),
                TestVertebratesIdentifiers.Species.NotFound.name, Instant.parse("2026-07-01T00:00:00Z"), null, null, null,
                null);

        assertThatThrownBy(() -> source.insert(unknown)).isInstanceOf(ForeignKeyConstraintException.class);
    }
}
