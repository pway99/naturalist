package com.naturalist.vertebrates.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.EntityName;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebratesDomain;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Every vertebrates-owned name must resolve to a route the controller serves. */
class VertebratesLinkerTest {

    private final VertebratesLinker linker = new VertebratesLinker();

    @Test
    void linksEveryRankToItsPage() {
        assertThat(link(VertebrateOrderName.of("squamata"))).isEqualTo("/vertebrates/orders/squamata");
        assertThat(link(VertebrateFamilyName.of("viperidae"))).isEqualTo("/vertebrates/families/viperidae");
        assertThat(link(VertebrateGenusName.of("crotalus"))).isEqualTo("/vertebrates/genera/crotalus");
        assertThat(link(VertebrateSpeciesName.of("crotalus-oreganus"))).isEqualTo("/vertebrates/crotalus-oreganus");
    }

    @Test
    void leavesAnotherDomainsNameAlone() {
        assertThat(link(CladeName.of("aves"))).isNull();
    }

    private String link(EntityName name) {
        return linker.linkFor(new EntityRef(new VertebratesDomain(), name));
    }
}
