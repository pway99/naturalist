package com.naturalist.chemistry;

import com.naturalist.cache.InMemoryKeyedCaches;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchResults;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Spring Boot test composition for {@link ChemistryController} slice tests ({@code @WebMvcTest}): the controller
 * wired from {@link ChemistryTestContext} over one per-test-reset database, a catalog that holds no references, and
 * the shared {@link ConsoleSliceRenderConfiguration}, which converts path variables as the app does. No
 * {@code DomainServiceScan}, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ChemistryControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** A catalog that knows no slug and no reference. */
    private static final class EmptyCatalog implements Catalog {
        @Override
        public SearchResults search(String text) {
            return SearchResults.empty();
        }

        @Override
        public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
            return Set.of();
        }

        @Override
        public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
            return Map.of();
        }

        @Override
        public Optional<EntityRef> findBySlug(String slug) {
            return Optional.empty();
        }
    }

    @Bean
    ChemistryController chemistryController() {
        ChemistryTestContext context = ChemistryTestContext.create(DATABASE);
        return new ChemistryController(new DepictionRenderer(new InMemoryKeyedCaches()), new EmptyCatalog(), ref -> null,
                context.compoundQuery(), context.productQuery(), context.elementQuery());
    }
}
