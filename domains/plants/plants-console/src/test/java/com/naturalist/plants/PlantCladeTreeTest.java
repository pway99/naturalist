package com.naturalist.plants;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Each clade's page lives in the console that owns its region: here, arachnids, or insects. */
class PlantCladeTreeTest {

    @Test
    void pageUrl_plantCladesAndTheSharedRootStayInPlants() {
        assertThat(PlantCladeTree.pageUrl(step("angiosperms", CladeRegion.PLANT))).isEqualTo("/plants/clades/angiosperms");
        assertThat(PlantCladeTree.pageUrl(step("eukaryota", CladeRegion.ROOT))).isEqualTo("/plants/clades/eukaryota");
    }

    @Test
    void pageUrl_animalCladeCrossesToInsects() {
        assertThat(PlantCladeTree.pageUrl(step("arthropoda", CladeRegion.ANIMAL))).isEqualTo("/insects/clades/arthropoda");
    }

    @Test
    void pageUrl_arachnidCladeCrossesToArachnids() {
        assertThat(PlantCladeTree.pageUrl(step("arachnida", CladeRegion.ARACHNID))).isEqualTo("/arachnids/clades/arachnida");
    }

    @Test
    void pageUrl_vertebrateCladeCrossesToVertebrates() {
        assertThat(PlantCladeTree.pageUrl(step("aves", CladeRegion.VERTEBRATE))).isEqualTo("/vertebrates/clades/aves");
    }

    @Test
    void pageUrl_noStepHasNoPage() {
        assertThat(PlantCladeTree.pageUrl(null)).isNull();
    }

    @Test
    void pageUrl_anInvalidStepHasNoPage() {
        CladeStep namelessBookmark = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Magnoliids", null, null, Optional.empty(),
                CladeRegion.PLANT, null, List.of());

        assertThat(PlantCladeTree.pageUrl(namelessBookmark)).isNull();
    }

    @Test
    void pageUrl_anEolNodeLinksToItsTaxonPageHere() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Mesangiospermae", EolPageId.of("4077"), null,
                Optional.empty(), CladeRegion.PLANT, null, List.of());

        assertThat(PlantCladeTree.pageUrl(eolNode)).isEqualTo("/eol/pages/4077");
    }

    @Test
    void pageUrl_anEolNodeWithNoPageHasNoLink() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Mesangiospermae", null, null, Optional.empty(),
                CladeRegion.PLANT, null, List.of());

        assertThat(PlantCladeTree.pageUrl(eolNode)).isNull();
    }

    private static CladeStep step(String name, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), name, null, null, Optional.empty(), region, null,
                List.of());
    }
}
