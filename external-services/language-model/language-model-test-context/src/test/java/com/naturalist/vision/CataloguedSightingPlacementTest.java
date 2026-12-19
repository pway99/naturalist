package com.naturalist.vision;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The vision mock and EOL's mock share identifiers: EOL places what the model names on the page it is catalogued under. */
class CataloguedSightingPlacementTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void everySighting_isPlacedByEolOnItsOwnPage() {
        assertThat(nte.get(NaturalistDatabase.class).getNamed(CataloguedSightingTestEntitySource.class).entityStream())
                .allSatisfy(sighting -> assertThat(placed(sighting)).as(sighting.target())
                        .isEqualTo(sighting.pageId()));
    }

    @Test
    void theTestIdentifiers_areTheCatalogues() {
        assertThat(nte.get(NaturalistDatabase.class).getNamed(CataloguedSightingTestEntitySource.class).entityStream())
                .extracting(CataloguedSighting::pageId, CataloguedSighting::target)
                .containsExactlyInAnyOrder(
                        tuple(TestVisionIdentifiers.CrabSpider.page, TestVisionIdentifiers.CrabSpider.target),
                        tuple(TestVisionIdentifiers.HoneyBee.page, TestVisionIdentifiers.HoneyBee.target),
                        tuple(TestVisionIdentifiers.Monarch.page, TestVisionIdentifiers.Monarch.target),
                        tuple(TestVisionIdentifiers.CoastLiveOak.page, TestVisionIdentifiers.CoastLiveOak.target));
    }

    private EolPageId placed(CataloguedSighting sighting) {
        return nte.get(EolHierarchyQuery.class).taxa().place(new EolProposedLineage(sighting.kingdom(),
                sighting.className(), sighting.order(), sighting.family(), sighting.genus(), sighting.species()))
                .placed().pageId();
    }
}
