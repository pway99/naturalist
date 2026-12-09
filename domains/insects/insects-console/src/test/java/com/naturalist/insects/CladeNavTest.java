package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each clade's page lives in the console that owns its region: plants, arachnids, or here. */
class CladeNavTest {

    @Test
    void pageUrl_insectAndSharedAnimalCladesStayInInsects() {
        assertThat(CladeNav.pageUrl(step("insecta", CladeRegion.ANIMAL))).isEqualTo("/insects/clades/insecta");
        assertThat(CladeNav.pageUrl(step("arthropoda", CladeRegion.ANIMAL))).isEqualTo("/insects/clades/arthropoda");
        assertThat(CladeNav.pageUrl(step("eukaryota", CladeRegion.ROOT))).isEqualTo("/insects/clades/eukaryota");
    }

    @Test
    void pageUrl_plantCladeCrossesToPlants() {
        assertThat(CladeNav.pageUrl(step("angiosperms", CladeRegion.PLANT))).isEqualTo("/plants/clades/angiosperms");
    }

    @Test
    void pageUrl_arachnidCladeCrossesToArachnids() {
        assertThat(CladeNav.pageUrl(step("arachnida", CladeRegion.ARACHNID))).isEqualTo("/arachnids/clades/arachnida");
    }

    @Test
    void pageUrl_refusesNoStep() {
        assertThatThrownBy(() -> CladeNav.pageUrl(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void pageUrl_refusesAnInvalidStep() {
        CladeStep namelessBookmark = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Blattoidea", null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThatThrownBy(() -> CladeNav.pageUrl(namelessBookmark)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void pageUrl_anEolNodeLinksOutToItsEolPage() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Blattoidea", EolPageId.of("3016961"),
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());

        assertThat(CladeNav.pageUrl(eolNode)).isEqualTo("https://eol.org/pages/3016961");
    }

    @Test
    void pageUrl_anEolNodeWithNoPageHasNoLink() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Blattoidea", null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(CladeNav.pageUrl(eolNode)).isNull();
    }

    private static CladeStep step(String name, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), name, null, Optional.empty(), region, null,
                List.of());
    }
}
