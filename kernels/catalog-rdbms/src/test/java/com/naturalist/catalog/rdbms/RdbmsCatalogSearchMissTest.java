package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.SearchMisses;
import com.naturalist.resilience.Resilience;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A search the mapper answers with no rows is counted on {@link SearchMisses#METER},
 * tagged with its trimmed, lowercased query.
 */
class RdbmsCatalogSearchMissTest {

    private SimpleMeterRegistry meters;

    @BeforeEach
    void addMeters() {
        meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void removeMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void aMissIsCountedUnderItsNormalizedQuery() {
        Catalog catalog = RdbmsCatalogAssembly.from(new EmptyMapper(),
                CatalogTestRegistry.domains(), CatalogTestRegistry.reconstructors(), List.of(), Resilience.noOp());

        assertEquals(0, catalog.search("  Wollemi Pine ").stream().count());

        Counter counter = meters.find(SearchMisses.METER).tag("query", "wollemi pine").counter();
        assertNotNull(counter);
        assertEquals(1.0, counter.count());
    }

    /** A null text is a caller's mistake, counted at {@code WARN}; a blank one is an empty search, not counted. */
    @Test
    void aNullTextIsCountedAndABlankOneIsNot() {
        Catalog catalog = RdbmsCatalogAssembly.from(new EmptyMapper(),
                CatalogTestRegistry.domains(), CatalogTestRegistry.reconstructors(), List.of(), Resilience.noOp());

        assertEquals(0, catalog.search(null).stream().count());
        assertEquals(0, catalog.search("   ").stream().count());

        Counter text = meters.find("naturalist.invariant.check")
                .tag("name", "RdbmsCatalog.search.text")
                .tag("kind", "argument")
                .tag("level", "warn")
                .tag("outcome", "violated")
                .counter();
        assertNotNull(text);
        assertEquals(1.0, text.count());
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
}
