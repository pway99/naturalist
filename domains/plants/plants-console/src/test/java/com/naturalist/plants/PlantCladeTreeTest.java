package com.naturalist.plants;

import com.naturalist.clades.Angiosperms;
import com.naturalist.clades.Arachnida;
import com.naturalist.clades.Arthropoda;
import com.naturalist.clades.Eukaryota;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Each clade's page lives in the console that owns it: here, arachnids, or insects. */
class PlantCladeTreeTest {

    @Test
    void pageUrl_plantCladesAndTheSharedRootStayInPlants() {
        assertThat(PlantCladeTree.pageUrl(new Angiosperms())).isEqualTo("/plants/clades/angiosperms");
        assertThat(PlantCladeTree.pageUrl(new Eukaryota())).isEqualTo("/plants/clades/eukaryota");
    }

    @Test
    void pageUrl_animalCladeCrossesToInsects() {
        assertThat(PlantCladeTree.pageUrl(new Arthropoda())).isEqualTo("/insects/clades/arthropoda");
    }

    @Test
    void pageUrl_arachnidCladeCrossesToArachnids() {
        assertThat(PlantCladeTree.pageUrl(new Arachnida())).isEqualTo("/arachnids/clades/arachnida");
    }
}
