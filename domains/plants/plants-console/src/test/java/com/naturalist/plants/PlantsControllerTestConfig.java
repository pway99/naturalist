package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@SpringBootConfiguration
@Import(com.naturalist.spring.console.ConsoleSliceRenderConfiguration.class)
class PlantsControllerTestConfig {
    /** The slice's single in-memory database, registered by the slice test and wired into the beans below. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final PlantsJournalQueryFake JOURNAL = new PlantsJournalQueryFake();

    @Bean
    PlantsController plantsController() {
        PlantsTestContext plants = PlantsTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new PlantsController(
                plants.plantQuery(),
                plants.cultivarQuery(),
                plants.seedLineageQuery(),
                plants.plantProgramQuery(),
                plants.phytochemicalConstituentQuery(),
                clades.treeOfLifeQuery(),
                JOURNAL);
    }
}
