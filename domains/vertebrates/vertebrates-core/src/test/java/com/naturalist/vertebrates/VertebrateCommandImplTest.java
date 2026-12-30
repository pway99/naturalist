package com.naturalist.vertebrates;

import com.naturalist.RandomValue;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateCommandImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateCommand command;
    @Wired
    VertebrateQuery query;

    @Test
    void insertFamily_thenQueryFindsIt() {
        VertebrateFamily family = new VertebrateFamily(
                VertebrateFamilyName.of("test-command-family"),
                TestVertebratesIdentifiers.VertebrateOrders.Squamata.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string()),
                Set.of(),
                null, null);

        command.families().insert(family);

        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.families().forOrderName(TestVertebratesIdentifiers.VertebrateOrders.Squamata.name).stream())
                .extracting(VertebrateFamily::name)
                .contains(family.name());
    }

    @Test
    void insertObservationThenImage_imageReferencesObservation() {
        OrganismObservation<VertebrateObservationId, VertebrateRankName> observation = new OrganismObservation<>(
                VertebrateObservationId.create(),
                NaturalistName.of("patrick-way"),
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-20T09:00:00Z"),
                "on a fence post",
                null,
                null,
                null);
        command.observations().insert(observation);
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image = new OrganismImage<>(
                VertebrateImageId.create(),
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-20T09:00:00Z"),
                PhotoId.create(),
                observation.id());

        command.images().insert(image);

        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id()).orElseThrow().observationId()).isEqualTo(observation.id());
    }
}
