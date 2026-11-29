package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.SearchResults;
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
 * A row whose {@code kind} no {@code MatchKind} names (the mapper's CASE and the enum drifted apart)
 * is skipped and counted at WARN, and the rest of the search still answers.
 */
class RdbmsCatalogKindDriftTest {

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
    void anUnknownKindIsSkippedAndCounted() {
        Catalog catalog = RdbmsCatalogAssembly.from(new FixedMapper(List.of(
                        row("apis-mellifera", "insect-species", "EXACT_SLUG"),
                        row("apis", "insect-genus", "RENAMED_KIND"))),
                CatalogTestRegistry.domains(), CatalogTestRegistry.reconstructors(), List.of(), Resilience.noOp());

        SearchResults results = catalog.search("apis");

        assertEquals(1, results.stream().count());
        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "RdbmsCatalog.search.kind").tag("outcome", "violated").counter();
        assertNotNull(counter);
        assertEquals(1.0, counter.count());
        assertEquals("warn", counter.getId().getTag("level"));
    }

    private static CatalogTokenRow row(String slug, String entityType, String kind) {
        CatalogTokenRow row = new CatalogTokenRow();
        row.slug = slug;
        row.domain = "insects";
        row.entityType = entityType;
        row.matchedToken = "apis";
        row.kind = kind;
        row.sim = 1.0;
        return row;
    }

    private record FixedMapper(List<CatalogTokenRow> rows) implements CatalogSearchMapper {
        @Override
        public List<CatalogTokenRow> search(String q) {
            return rows;
        }

        @Override
        public CatalogTokenRow findBySlug(String slug) {
            return null;
        }

        @Override
        public List<CatalogTokenRow> distinctDomainTypes() {
            return List.of(row("apis-mellifera", "insect-species", null), row("apis", "insect-genus", null));
        }
    }
}
