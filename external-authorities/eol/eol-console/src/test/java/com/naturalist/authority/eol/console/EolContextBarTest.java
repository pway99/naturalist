package com.naturalist.authority.eol.console;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Each clade's page lives in the console that owns its region. */
class EolContextBarTest {

    @Test
    void pageUrl_goesToTheConsoleThatOwnsTheClade() {
        assertThat(EolContextBar.pageUrl(step("arachnida", CladeRegion.ARACHNID))).isEqualTo("/arachnids/clades/arachnida");
        assertThat(EolContextBar.pageUrl(step("angiosperms", CladeRegion.PLANT))).isEqualTo("/plants/clades/angiosperms");
        assertThat(EolContextBar.pageUrl(step("aves", CladeRegion.VERTEBRATE))).isEqualTo("/vertebrates/clades/aves");
        assertThat(EolContextBar.pageUrl(step("insecta", CladeRegion.ANIMAL))).isEqualTo("/insects/clades/insecta");
        assertThat(EolContextBar.pageUrl(step("eukaryota", CladeRegion.ROOT))).isEqualTo("/insects/clades/eukaryota");
    }

    private static CladeStep step(String slug, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(slug), slug, null, null, Optional.empty(), region, null,
                List.of());
    }
}
