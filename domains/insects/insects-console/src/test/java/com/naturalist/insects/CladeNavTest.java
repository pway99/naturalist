package com.naturalist.insects;

import com.naturalist.clades.Angiosperms;
import com.naturalist.clades.Arachnida;
import com.naturalist.clades.Arthropoda;
import com.naturalist.clades.Eukaryota;
import com.naturalist.clades.Insecta;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Each clade's page lives in the console that owns it: plants, arachnids, or here. */
class CladeNavTest {

    @Test
    void pageUrl_insectAndSharedAnimalCladesStayInInsects() {
        assertThat(CladeNav.pageUrl(new Insecta())).isEqualTo("/insects/clades/insecta");
        assertThat(CladeNav.pageUrl(new Arthropoda())).isEqualTo("/insects/clades/arthropoda");
        assertThat(CladeNav.pageUrl(new Eukaryota())).isEqualTo("/insects/clades/eukaryota");
    }

    @Test
    void pageUrl_plantCladeCrossesToPlants() {
        assertThat(CladeNav.pageUrl(new Angiosperms())).isEqualTo("/plants/clades/angiosperms");
    }

    @Test
    void pageUrl_arachnidCladeCrossesToArachnids() {
        assertThat(CladeNav.pageUrl(new Arachnida())).isEqualTo("/arachnids/clades/arachnida");
    }
}
