package com.naturalist.console.catalog;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.EntityReferences;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.GraphQuery;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.DomainServiceScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;

/**
 * Composition root for the {@link Catalog} consumed by both the
 * cross-domain search surface ({@code SearchController}) and per-domain
 * back-reference panels ({@code ChemistryController} for M8).
 *
 * <h2>How wiring works</h2>
 * {@link DomainServiceScan} discovers every {@code @DomainService}-annotated
 * class on the classpath under the pilot base packages
 * ({@code com.naturalist.catalog}, {@code com.naturalist.plants}) and
 * registers it as a Spring bean. Spring then collects every {@link DomainId},
 * {@link CatalogContribution}, and {@link EntityReferences} bean and feeds
 * them to the catalog. Adding a new contribution becomes
 * a single annotation on a class — no edit to this file.
 *
 * <h2>Which catalog</h2>
 * The classpath decides, as it does for the repositories: the scan finds the Postgres adapter in
 * {@code catalog-rdbms}, which searches the live tables. App-level tests have no database, so that jar is off
 * their classpath and {@code InMemoryCatalogConfiguration}, in the test sources, supplies the in-memory one.
 */
@Configuration
@Import(DomainServiceScan.class)
public class CatalogConfiguration {

    @Bean
    RelationshipGraph relationshipGraph(List<EntityRelations> providers, Resilience resilience) {
        return new RelationshipGraph(providers, resilience);
    }

    /**
     * The one query behind the console's graph and the API's (ADR-030 D4); the linker is the composite, and the journal
     * says where a sighting is recorded.
     */
    @Bean
    GraphQuery graphQuery(RelationshipGraph relationshipGraph, EntityRefLinker linker, SightingLinker sightings) {
        return new GraphQuery(relationshipGraph, linker, sightings);
    }
}
