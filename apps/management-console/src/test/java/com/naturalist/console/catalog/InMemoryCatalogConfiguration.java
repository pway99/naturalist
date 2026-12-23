package com.naturalist.console.catalog;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityReferences;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.resilience.Resilience;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * The {@link Catalog} of the app-level tests, which run without a database: the in-memory adapter over the same
 * scanned contributions. The running app's is the Postgres adapter, whose jar is off this classpath.
 */
@Configuration
public class InMemoryCatalogConfiguration {

    @Bean
    Catalog catalog(List<DomainId> domains,
                    List<CatalogContribution> contributions,
                    List<EntityReferences<?>> providers,
                    Resilience resilience) {
        return CatalogAssembly.from(domains, contributions, providers, resilience);
    }
}
