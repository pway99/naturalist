package com.naturalist.console.catalog;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.MatchKind;
import com.naturalist.catalog.SearchResults;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that the wiring assembles a working {@link Catalog} from
 * {@code @DomainService}-annotated beans alone — no per-domain wiring
 * code in {@link CatalogConfiguration}.
 *
 * <p>The "Aristolochia californica" resolution exercises the full plants
 * pilot chain: {@code PlantsDomain} (DomainId) →
 * {@code PlantsCatalogContribution} (CatalogContribution) →
 * {@code PlantEntityQueryImpl} → {@code PlantSpeciesEntityRepositoryMock} →
 * {@code NaturalistDatabase}. A regression in any link breaks
 * {@link #resolvesPlantBySlug()} or {@link #resolvesPlantByGenusToken()}.
 *
 * <p>The discovery assertions ({@link #discoversEveryDomainSubtype()},
 * {@link #discoversEveryDomainLinker()}) cover M7's broadened scan
 * scope: chemistry and insects ship only a {@link DomainId} subtype and
 * an {@link EntityRefLinker} today (no contribution, no provider), and
 * those minimal beans must still be picked up by
 * {@code DomainServiceScan} now that it covers the full
 * {@code com.naturalist} root. A new domain landing tomorrow with the
 * same minimal shape is automatically covered without an edit here.
 */
@SpringBootTest
class CatalogConfigurationTest {

    @Autowired
    Catalog catalog;

    @Autowired
    List<DomainId> domains;

    @Autowired
    List<EntityRefLinker> linkers;

    @Test
    void resolvesPlantBySlug() {
        SearchResults results = catalog.search("aristolochia-californica");
        assertThat(results.stream())
                .anySatisfy(hit -> {
                    assertThat(NamedValues.value(hit.target().name())).isEqualTo("aristolochia-californica");
                    assertThat(hit.kind()).isEqualTo(MatchKind.EXACT_SLUG);
                });
    }

    @Test
    void resolvesPlantByGenusToken() {
        SearchResults results = catalog.search("Aristolochia");
        assertThat(results.stream())
                .anySatisfy(hit ->
                        assertThat(NamedValues.value(hit.target().name())).isEqualTo("aristolochia-californica"));
    }

    @Test
    void discoversEveryDomainSubtype() {
        assertThat(domains)
                .extracting(DomainId::value)
                .contains("plants", "chemistry", "insects");
    }

    @Test
    void discoversEveryDomainLinker() {
        assertThat(linkers)
                .extracting(linker -> linker.getClass().getSimpleName())
                .contains("PlantsLinker", "ChemistryLinker", "InsectsLinker");
    }
}
