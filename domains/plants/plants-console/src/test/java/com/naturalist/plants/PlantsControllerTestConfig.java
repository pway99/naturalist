package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.events.DomainEvents;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@SpringBootConfiguration
@Import(com.naturalist.spring.console.ConsoleSliceRenderConfiguration.class)
class PlantsControllerTestConfig {
    /** The slice's single in-memory database, registered by the slice test and wired into the beans below. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /**
     * The journal the rank pages read the signed-in naturalist's own sightings from: the real one, over {@link #DATABASE}.
     * It records each read and refuses any but these.
     */
    static final EcologyRecordingJournalQuery RECORDED_JOURNAL = EcologyTestContext.recordingJournalQuery(DATABASE,
            "sightings.forNaturalistAndParticipant", "photos.forSightings");

    /** The events the Redescribe button published: the slice's {@link DomainEvents} deliver each here as it is published. */
    static final List<ValueObject> PUBLISHED = new CopyOnWriteArrayList<ValueObject>();

    private static final DomainEvents EVENTS = recordingEvents();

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
                RECORDED_JOURNAL);
    }

    @Bean
    PlantRedescribeController plantRedescribeController() {
        return new PlantRedescribeController(PlantsTestContext.create(DATABASE).plantQuery(), EVENTS);
    }

    private static DomainEvents recordingEvents() {
        DomainEvents events = DomainEvents.immediate();
        events.subscribe(ValueObject.class, PUBLISHED::add);
        return events;
    }
}
