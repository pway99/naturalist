package com.naturalist.catalog.rdbms;

import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.DomainId;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.ddd.EntityName;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantSpeciesName;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Shared full registry for the {@code kernels/catalog-rdbms} IT suite. The standing Postgres
 * {@code catalog_search_token} view fans in every participating domain, and
 * {@link com.naturalist.catalog.rdbms.RdbmsCatalogAssembly#from} validates its registry against
 * *every* domain/entity_type the live view emits — not just the ones a given test cares about
 * (see {@code RdbmsCatalogAssembly#validateRegistry}). Each per-domain IT (insects, plants,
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
        return List.of(new TestInsects(), new TestArachnids(), new TestPlants(), new TestChemistry());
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
                Map.entry("plant-order", (Function<String, EntityName>) PlantOrderName::of),
                Map.entry("plant-family", (Function<String, EntityName>) PlantFamilyName::of),
                Map.entry("plant-genus", (Function<String, EntityName>) PlantGenusName::of),
                Map.entry("plant-species", (Function<String, EntityName>) PlantSpeciesName::of),
                Map.entry("element", (Function<String, EntityName>) ElementName::of),
                Map.entry("compound", (Function<String, EntityName>) CompoundName::of));
    }
}
