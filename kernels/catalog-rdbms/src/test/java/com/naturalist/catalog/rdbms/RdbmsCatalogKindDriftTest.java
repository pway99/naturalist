package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.SearchResults;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.resilience.Resilience;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A row whose {@code kind} no {@code MatchKind} names (the mapper's CASE and the enum drifted apart)
 * is skipped and counted at WARN, and the rest of the search still answers.
 */
class RdbmsCatalogKindDriftTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void anUnknownKindIsSkippedAndCounted() {
        Catalog catalog = RdbmsCatalogAssembly.from(new FixedMapper(List.of(
                        row("apis-mellifera", "insect-species", "EXACT_SLUG"),
                        row("apis", "insect-genus", "RENAMED_KIND"))),
                CatalogTestRegistry.domains(), CatalogTestRegistry.reconstructors(), List.of(), Resilience.noOp());

        SearchResults results = catalog.search("apis");

        assertEquals(1, results.stream().count());
        assertThat(counts.violations("RdbmsCatalog.search.kind"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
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
