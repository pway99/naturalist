package com.naturalist.chemistry;

import com.naturalist.cache.InMemoryKeyedCaches;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot test composition for {@link ChemistryController} slice tests ({@code @WebMvcTest}): the controller
 * wired from {@link ChemistryTestContext} over one per-test-reset database, the real catalog of chemistry's own
 * entities, which holds no back-references, and the shared {@link ConsoleSliceRenderConfiguration}, which converts
 * path variables as the app does. No {@code DomainServiceScan}, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ChemistryControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    ChemistryController chemistryController() {
        ChemistryTestContext context = ChemistryTestContext.create(DATABASE);
        return new ChemistryController(new DepictionRenderer(new InMemoryKeyedCaches()),
                CatalogAssembly.from(context.catalogContribution()), ref -> null,
                context.compoundQuery(), context.productQuery(), context.elementQuery());
    }
}
