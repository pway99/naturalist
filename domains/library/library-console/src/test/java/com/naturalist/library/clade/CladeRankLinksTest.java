package com.naturalist.library.clade;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectsTestContext;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CladeRankLinksTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    /** The catalog assembled from what insects adds to it. */
    private Catalog insects() {
        return CatalogAssembly.from(InsectsTestContext.create(nte).catalogContribution());
    }

    /** Linker stub mapping a ref's slug to a URL, or null for unhandled types. */
    private static EntityRefLinker linkerWith(Map<String, String> urlBySlug) {
        return ref -> urlBySlug.get(NamedValues.value(ref.name()));
    }

    @Test
    void insectaShortCircuitsToOrdersLanding() {
        String url = CladeRankLinks.forStep(insects(), linkerWith(Map.of()), "insecta", LinealRank.CLASS);

        assertThat(url).isEqualTo("/insects/orders");
    }

    @Test
    void resolvedFamilyLinksToItsCatalogPage() {
        EntityRefLinker linker = linkerWith(Map.of("papilionidae", "/insects/families/papilionidae"));

        String url = CladeRankLinks.forStep(insects(), linker, "papilionidae", LinealRank.FAMILY);

        assertThat(url).isEqualTo("/insects/families/papilionidae");
    }

    @Test
    void resolvedOrderLinksToItsCatalogPage() {
        EntityRefLinker linker = linkerWith(Map.of("lepidoptera", "/insects/orders/lepidoptera"));

        String url = CladeRankLinks.forStep(insects(), linker, "lepidoptera", LinealRank.ORDER);

        assertThat(url).isEqualTo("/insects/orders/lepidoptera");
    }

    @Test
    void unmappedFamilyFallsBackToRankConcept() {
        // Termitoidae is a ranked FAMILY clade with no insects family entity.
        EntityRefLinker linker = linkerWith(Map.of("termitoidae", "/not-catalogued"));

        String url = CladeRankLinks.forStep(insects(), linker, "termitoidae", LinealRank.FAMILY);

        assertThat(url).isEqualTo("/concepts/family");
    }

    @Test
    void rankAboveTheCatalogFallsBackToConcept() {
        // Kingdom Animalia sits above the insects catalog entirely.
        EntityRefLinker linker = linkerWith(Map.of("animalia", "/not-catalogued"));

        String url = CladeRankLinks.forStep(insects(), linker, "animalia", LinealRank.KINGDOM);

        assertThat(url).isEqualTo("/concepts/kingdom");
    }

    @Test
    void resolvedRefWithNoLinkerFallsBackToConcept() {
        // The catalog owns the slug, but no linker recognises its type.
        String url = CladeRankLinks.forStep(insects(), linkerWith(Map.of()), "papilionidae", LinealRank.FAMILY);

        assertThat(url).isEqualTo("/concepts/family");
    }
}
