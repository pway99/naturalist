package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.SearchHit;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every surface form a domain's {@code CatalogContribution} emits is also a row of its
 * {@code <domain>_catalog_token} view, so a name found through one adapter is found through the other.
 */
class RdbmsCatalogSurfaceFormsIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private Catalog catalog() {
        return CatalogTestRegistry.catalog(rdbms.mapper(CatalogSearchMapper.class));
    }

    private List<String> slugsFoundBy(String text) {
        return catalog().search(text).stream()
                .map(hit -> NamedValues.value(hit.target().name()))
                .toList();
    }

    @Test
    void aSpeciesIsFoundByItsFullScientificName() {
        assertThat(slugsFoundBy("Apis mellifera")).contains("apis-mellifera");
        assertThat(slugsFoundBy("phidippus audax")).contains("phidippus-audax");
        assertThat(slugsFoundBy("Aristolochia californica")).contains("aristolochia-californica");
    }

    @Test
    void aSpeciesIsFoundByItsAbbreviatedScientificName() {
        assertThat(slugsFoundBy("A. mellifera")).contains("apis-mellifera");
        assertThat(slugsFoundBy("P. audax")).contains("phidippus-audax");
        assertThat(slugsFoundBy("A. californica")).contains("aristolochia-californica");
    }

    @Test
    void aProductIsFoundByItsSlugAndDisplayName() {
        assertThat(catalog().search("neem-oil").stream().map(SearchHit::target))
                .anySatisfy(ref -> assertThat(ref.name()).isEqualTo(ProductName.of("neem-oil")));
        assertThat(slugsFoundBy("Azadirachtin Amendment")).contains("neem-oil");
    }

    @Test
    void aCompoundIsFoundByItsFormula() {
        assertThat(slugsFoundBy("C35H44O16")).contains("azadirachtin");
    }
}
