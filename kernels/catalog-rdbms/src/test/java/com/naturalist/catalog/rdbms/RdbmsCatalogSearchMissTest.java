package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.SearchMisses;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A search the mapper answers with no rows is counted on {@link SearchMisses#METER},
 * tagged with its trimmed, lowercased query.
 */
class RdbmsCatalogSearchMissTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void aMissIsCountedUnderItsNormalizedQuery() {
        Catalog catalog = CatalogTestRegistry.catalog(new EmptyMapper());

        assertEquals(0, catalog.search("  Wollemi Pine ").stream().count());

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "wollemi pine".equals(r.tag("query")))
                .hasSize(1);
    }

    /** A null text is a caller's mistake, counted at {@code WARN}; a blank one is an empty search, not counted. */
    @Test
    void aNullTextIsCountedAndABlankOneIsNot() {
        Catalog catalog = CatalogTestRegistry.catalog(new EmptyMapper());

        assertEquals(0, catalog.search(null).stream().count());
        assertEquals(0, catalog.search("   ").stream().count());

        assertThat(counts.violations("RdbmsCatalog.search.text"))
                .filteredOn(r -> "argument".equals(r.kind()) && "warn".equals(r.level()))
                .hasSize(1);
    }

    private record EmptyMapper() implements CatalogSearchMapper {
        @Override
        public List<CatalogTokenRow> search(String q) {
            return List.of();
        }

        @Override
        public CatalogTokenRow findBySlug(String slug) {
            return null;
        }

        @Override
        public List<CatalogTokenRow> distinctDomainTypes() {
            return List.of();
        }
    }

    /** A null is a caller's mistake, counted once at {@code WARN}; a blank slug is one nothing has, not counted. */
    @Test
    void aMissingSlugTypeOrTarget_isAnsweredEmpty_andCountedOnce() {
        Catalog catalog = CatalogTestRegistry.catalog(new EmptyMapper());

        assertThat(catalog.findBySlug(null)).isEmpty();
        assertThat(catalog.findBySlug("  ")).isEmpty();
        assertThat(catalog.domainsReferencing(null)).isEmpty();
        assertThat(catalog.findReferencesTo(null)).isEmpty();

        assertThat(counts.violations("RdbmsCatalog.findBySlug.slug")).hasSize(1);
        assertThat(counts.violations("RdbmsCatalog.domainsReferencing.referenceType")).hasSize(1);
        assertThat(counts.violations("RdbmsCatalog.findReferencesTo.target")).hasSize(1);
        assertThat(counts.all()).filteredOn(count -> count.name().startsWith("ReferenceRouting.")).isEmpty();
    }
}
