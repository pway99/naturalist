package com.naturalist.ecology.journal;

import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantsDomain;

import java.util.List;
import java.util.stream.Stream;

/**
 * A catalogue holding the four organisms the ecology fixtures name, the swallowtail's genus and family and a spider a
 * correction may move them to, and not white clover.
 */
final class EcologyTestCatalog {

    private EcologyTestCatalog() {
    }

    static Catalog create() {
        return CatalogAssembly.from(List.of(
                contribution(new InsectsDomain(), EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.HONEY_BEE,
                        EcologyFixtureRefs.BATTUS, EcologyFixtureRefs.PAPILIONIDAE),
                contribution(new PlantsDomain(), EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.BORAGE),
                contribution(new ArachnidsDomain(), EcologyFixtureRefs.YELLOW_GARDEN_SPIDER)));
    }

    private static CatalogContribution contribution(DomainId domain, EntityRef... refs) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchableEntity> searchableEntities() {
                return Stream.of(refs)
                        .map(ref -> new SearchableEntity(ref, Stream.of(ref.displayLabel())));
            }
        };
    }
}
