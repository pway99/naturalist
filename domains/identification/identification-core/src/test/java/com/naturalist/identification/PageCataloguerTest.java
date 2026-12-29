package com.naturalist.identification;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What makes a {@link PageCataloguer.Landing} valid; the lookup and the landing are the commands' tests. */
class PageCataloguerTest {

    private static final EolTaxon APIS = new EolTaxon(EolTaxonName.fromTaxonId("EOL-000000000001"), null, "Apis",
            "Apis", null, null, EolPageId.of("1"), null, new EolProvenance("dh-3-2", "EOL", null));
    private static final EolPlacement PLACED = placement(APIS, EolLineage.of(List.of(APIS)));

    private final IdentificationReceiverMock receiver = IdentificationReceiverMock.insects();

    @Test
    void landing_placedWithAReceiver_isValid() {
        assertThat(violations(new PageCataloguer.Landing(PLACED, receiver, null))).isEmpty();
        assertThat(violations(new PageCataloguer.Landing(PLACED, receiver, receiver.ref()))).isEmpty();
    }

    @Test
    void landing_thatIsNotPlaced_isInvalid() {
        assertThat(violations(new PageCataloguer.Landing(null, receiver, null))).containsExactly("placement");
        assertThat(violations(new PageCataloguer.Landing(placement(null, null), receiver, null)))
                .containsExactly("placed");
    }

    @Test
    void landing_withoutAReceiver_isInvalid() {
        assertThat(violations(new PageCataloguer.Landing(PLACED, null, null))).containsExactly("receiver");
    }

    @Test
    void landing_onARankWithoutADomain_isInvalid() {
        EntityRef broken = new EntityRef(null, receiver.ref().name());

        assertThat(violations(new PageCataloguer.Landing(PLACED, receiver, broken))).containsExactly("held.domain");
    }

    private static EolPlacement placement(@Nullable EolTaxon placed, @Nullable EolLineage lineage) {
        return new EolPlacement(placed, lineage, List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static Set<String> violations(PageCataloguer.Landing landing) {
        return Observer.forClass(PageCataloguerTest.class)
                .state("violations", s -> s
                        .valueObject(landing, "landing"))
                .violationNamesRemovingPrefix("PageCataloguerTest.violations.landing.");
    }
}
