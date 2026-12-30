package com.naturalist.catalog.rdbms;

import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.ddd.EntityName;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.resilience.Resilience;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Shared full registry for the {@code kernels/catalog-rdbms} IT suite. The standing Postgres
 * {@code catalog_search_token} view fans in every participating domain, and
 * {@link RdbmsCatalog} validates its registry against
 * *every* domain/entity_type the live view emits — not just the ones a given test cares about
 * (see {@code RdbmsCatalog#refuseUnregisteredTypes}). Each per-domain IT (insects, plants,
 * chemistry) therefore needs the full registry, not just its own slice; centralizing it here
 * means adding a new participating domain touches one file instead of forcing every existing IT
 * to widen its own inline copy again (as plants did to {@code RdbmsCatalogIT}, and chemistry
 * would otherwise do to both insects and plants).
 */
final class CatalogTestRegistry {

    private CatalogTestRegistry() {
    }

    // Test-local DomainId records — kept decoupled from the production *-api modules. Slug
    // values match the seeded catalog_search_token rows' domain column.
    private record TestInsects() implements DomainId {
        @Override
        public String value() {
            return "insects";
        }
    }

    private record TestArachnids() implements DomainId {
        @Override
        public String value() {
            return "arachnids";
        }
    }

    private record TestVertebrates() implements DomainId {
        @Override
        public String value() {
            return "vertebrates";
        }
    }

    private record TestPlants() implements DomainId {
        @Override
        public String value() {
            return "plants";
        }
    }

    private record TestChemistry() implements DomainId {
        @Override
        public String value() {
            return "chemistry";
        }
    }

    static List<DomainId> domains() {
        return List.of(new TestInsects(), new TestArachnids(), new TestVertebrates(), new TestPlants(), new TestChemistry());
    }

    static Map<String, Function<String, EntityName>> reconstructors() {
        return Map.ofEntries(
                Map.entry("insect-order", (Function<String, EntityName>) InsectOrderName::of),
                Map.entry("insect-family", (Function<String, EntityName>) InsectFamilyName::of),
                Map.entry("insect-genus", (Function<String, EntityName>) InsectGenusName::of),
                Map.entry("insect-species", (Function<String, EntityName>) InsectSpeciesName::of),
                Map.entry("arachnid-order", (Function<String, EntityName>) ArachnidOrderName::of),
                Map.entry("arachnid-family", (Function<String, EntityName>) ArachnidFamilyName::of),
                Map.entry("arachnid-genus", (Function<String, EntityName>) ArachnidGenusName::of),
                Map.entry("arachnid-species", (Function<String, EntityName>) ArachnidSpeciesName::of),
                Map.entry("vertebrate-order", (Function<String, EntityName>) VertebrateOrderName::of),
                Map.entry("vertebrate-family", (Function<String, EntityName>) VertebrateFamilyName::of),
                Map.entry("vertebrate-genus", (Function<String, EntityName>) VertebrateGenusName::of),
                Map.entry("vertebrate-species", (Function<String, EntityName>) VertebrateSpeciesName::of),
                Map.entry("plant-order", (Function<String, EntityName>) PlantOrderName::of),
                Map.entry("plant-family", (Function<String, EntityName>) PlantFamilyName::of),
                Map.entry("plant-genus", (Function<String, EntityName>) PlantGenusName::of),
                Map.entry("plant-species", (Function<String, EntityName>) PlantSpeciesName::of),
                Map.entry("element", (Function<String, EntityName>) ElementName::of),
                Map.entry("compound", (Function<String, EntityName>) CompoundName::of),
                Map.entry("product", (Function<String, EntityName>) ProductName::of));
    }

    /** The catalog over {@code mapper}, with every domain and entity type registered. */
    static Catalog catalog(CatalogSearchMapper mapper) {
        return catalog(mapper, domains(), reconstructors());
    }

    static Catalog catalog(CatalogSearchMapper mapper, List<DomainId> domains,
                           Map<String, Function<String, EntityName>> entityNames) {
        return new RdbmsCatalog(mapper, domains, List.of(new NamesOnly(entityNames)), List.of(), Resilience.noOp());
    }

    /** A contribution that says how to rebuild names; the Postgres adapter reads nothing else of one. */
    private record NamesOnly(Map<String, Function<String, EntityName>> entityNames) implements CatalogContribution {
        @Override
        public DomainId domain() {
            return new TestInsects();
        }

        @Override
        public Stream<SearchEntry> searchEntries() {
            return Stream.empty();
        }
    }
}
