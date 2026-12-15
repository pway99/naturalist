package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidCommandImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidCommand command;
    @Wired
    ArachnidQuery query;

    @Test
    void insertFamily_thenQueryFindsIt() {
        ArachnidFamily family = new ArachnidFamily(
                ArachnidFamilyName.of("test-command-family"),
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string()),
                Set.of(),
                HuntingStrategy.AMBUSH,
                null);

        command.families().insert(family);

        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.families().forOrderName(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name).stream())
                .extracting(ArachnidFamily::name)
                .contains(family.name());
    }

    @Test
    void insertObservationThenImage_imageReferencesObservation() {
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = new OrganismObservation<>(
                ArachnidObservationId.create(),
                NaturalistName.of("patrick-way"),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-20T09:00:00Z"),
                "on the zinnia",
                null,
                null,
                null);
        command.observations().insert(observation);
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = new OrganismImage<>(
                ArachnidImageId.create(),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-20T09:00:00Z"),
                FileName.of("zinnia-crab-spider.jpg"),
                observation.id());

        command.images().insert(image);

        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id()).orElseThrow().observationId()).isEqualTo(observation.id());
    }
}
