package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.ValueObject;
import com.naturalist.events.DomainEvents;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

@SpringBootConfiguration
@Import(com.naturalist.spring.console.ConsoleSliceRenderConfiguration.class)
class PlantsControllerTestConfig {
    /** The slice's single in-memory database, registered by the slice test and wired into the beans below. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final PlantsJournalQueryFake JOURNAL = new PlantsJournalQueryFake();

    /** The events the Redescribe button published: the slice's {@link DomainEvents} records them, delivering nothing. */
    static final List<ValueObject> PUBLISHED = new CopyOnWriteArrayList<ValueObject>();

    private static final DomainEvents EVENTS = new DomainEvents() {
        @Override
        public <E extends ValueObject> void publish(E event) {
            PUBLISHED.add(event);
        }

        @Override
        public <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        }
    };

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

    @Bean
    PlantRedescribeController plantRedescribeController() {
        return new PlantRedescribeController(PlantsTestContext.create(DATABASE).plantQuery(), EVENTS);
    }
}
