package com.naturalist.plants;

import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantCommandImplTest {

    private static final PlantGenusName THYMUS = PlantGenusName.of("thymus");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantCommand command;
    @Wired
    PlantQuery query;

    @Test
    void insertSpecies_thenQueryFindsIt() {
        PlantSpecies species = new PlantSpecies(PlantSpeciesName.of("thymus-testensis"), THYMUS,
                TaxonomicSpecies.of("testensis"),
                new Description("A thyme.", "A small thyme.", "A low woody thyme.", "A low woody thyme in the gravel."),
                GrowthHabit.SUBSHRUB, LifeCycle.PERENNIAL, Set.of(), Set.of());

        command.species().insert(species);

        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void insertObservationThenImage_imageReferencesObservation() {
        OrganismObservation<PlantObservationId, PlantRankName> observation = new OrganismObservation<>(
                PlantObservationId.create(), NaturalistName.of("patrick-way"), THYMUS,
                Instant.parse("2026-07-20T09:00:00Z"), "in the gravel bed", null, null, null);
        command.observations().insert(observation);
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = new OrganismImage<>(
                PlantImageId.create(), THYMUS, Instant.parse("2026-07-20T09:00:00Z"),
                FileName.of("gravel-thyme.jpg"), observation.id());

        command.images().insert(image);

        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id()).orElseThrow().observationId()).isEqualTo(observation.id());
    }
}
