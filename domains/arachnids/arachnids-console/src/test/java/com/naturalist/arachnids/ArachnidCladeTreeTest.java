package com.naturalist.arachnids;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Each clade's page lives in the console that owns its region: here, plants, or insects. */
class ArachnidCladeTreeTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void pageUrl_arachnidCladesStayInArachnids() {
        assertThat(ArachnidCladeTree.pageUrl(step("arachnida", CladeRegion.ARACHNID)))
                .isEqualTo("/arachnids/clades/arachnida");
    }

    @Test
    void pageUrl_plantCladeCrossesToPlants() {
        assertThat(ArachnidCladeTree.pageUrl(step("angiosperms", CladeRegion.PLANT)))
                .isEqualTo("/plants/clades/angiosperms");
    }

    @Test
    void pageUrl_otherAnimalCladesAndTheSharedRootGoToInsects() {
        assertThat(ArachnidCladeTree.pageUrl(step("arthropoda", CladeRegion.ANIMAL)))
                .isEqualTo("/insects/clades/arthropoda");
        assertThat(ArachnidCladeTree.pageUrl(step("eukaryota", CladeRegion.ROOT)))
                .isEqualTo("/insects/clades/eukaryota");
    }

    @Test
    void pageUrl_vertebrateCladeCrossesToVertebrates() {
        assertThat(ArachnidCladeTree.pageUrl(step("aves", CladeRegion.VERTEBRATE)))
                .isEqualTo("/vertebrates/clades/aves");
    }

    @Test
    void pageUrl_noStepHasNoPage_andIsCounted() {
        assertThat(ArachnidCladeTree.pageUrl(null)).isNull();
        assertThat(nte.counts().violationsUnder("ArachnidCladeTree.pageUrl.step")).isNotEmpty();
    }

    @Test
    void pageUrl_anInvalidStepHasNoPage_andIsCounted() {
        CladeStep namelessBookmark = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Arachnida", null, null, Optional.empty(),
                CladeRegion.ARACHNID, null, List.of());

        assertThat(ArachnidCladeTree.pageUrl(namelessBookmark)).isNull();
        assertThat(nte.counts().violationsUnder("ArachnidCladeTree.pageUrl.step")).isNotEmpty();
    }

    @Test
    void pageUrl_anEolNodeLinksToItsTaxonPageHere() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Chelicerata", EolPageId.of("2634"), null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        assertThat(ArachnidCladeTree.pageUrl(eolNode)).isEqualTo("/eol/pages/2634");
    }

    @Test
    void pageUrl_anEolNodeWithNoPageHasNoLink() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Chelicerata", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(ArachnidCladeTree.pageUrl(eolNode)).isNull();
        assertThat(nte.counts().violationsUnder("ArachnidCladeTree.pageUrl.step")).isEmpty();
    }

    private static CladeStep step(String name, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), name, null, null, Optional.empty(), region, null,
                List.of());
    }
}
