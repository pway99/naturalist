package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.observation.OrganismImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class PlantImageTestEntitySourceTest
        extends TestEntitySourceTest<PlantImageId, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>, PlantImageTestEntitySource> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void magnolia_hasItsOwnObservation() {
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> magnolia =
                image(TestPlantsIdentifiers.PlantGenera.Magnolia.Images.Wide5905);
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> pipevine =
                image(TestPlantsIdentifiers.Plants.CaliforniaPipevine.Images.WideC072);

        assertThat(magnolia.parentName()).isEqualTo(TestPlantsIdentifiers.PlantGenera.Magnolia.name);
        assertThat(pipevine.parentName()).isEqualTo(TestPlantsIdentifiers.Plants.CaliforniaPipevine.name);
        assertThat(magnolia.observationId()).isNotNull().isNotEqualTo(pipevine.observationId());
        assertThat(nte.getNamed(PlantObservationTestEntitySource.class).entityStream()
                .filter(observation -> observation.id().equals(magnolia.observationId())))
                .singleElement()
                .satisfies(observation -> assertThat(observation.subject()).isEqualTo(magnolia.parentName()));
    }

    private OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image(PlantImageId id) {
        return nte.getNamed(PlantImageTestEntitySource.class).entityStream()
                .filter(image -> image.id().equals(id))
                .findFirst()
                .orElseThrow();
    }
}
