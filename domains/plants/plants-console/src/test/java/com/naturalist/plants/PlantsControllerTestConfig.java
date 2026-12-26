package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.Request;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationTestContext;
import com.naturalist.identification.RankPhotoQuery;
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

    /** Who may move a photo: the real rule, over {@link #DATABASE}'s photos. */
    static final IdentificationTestContext IDENTIFICATION = IdentificationTestContext.create(DATABASE);

    /** The events the Redescribe button published: the slice's {@link DomainEvents} deliver each here as it is published. */
    static final List<Request> REQUESTED = new CopyOnWriteArrayList<Request>();

    private static final DomainEvents EVENTS = recordingEvents();

    @Bean
    PlantsController plantsController() {
        return controller(IDENTIFICATION.rankPhotoQuery());
    }

    /** The controller under test, asking {@code rankPhotoQuery} which photos the viewer may move. */
    static PlantsController controller(RankPhotoQuery rankPhotoQuery) {
        PlantsTestContext plants = PlantsTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new PlantsController(
                plants.plantQuery(),
                plants.cultivarQuery(),
                plants.seedLineageQuery(),
                plants.plantProgramQuery(),
                plants.phytochemicalConstituentQuery(),
                clades.treeOfLifeQuery(),
                RECORDED_JOURNAL,
                rankPhotoQuery);
    }

    @Bean
    PlantRedescribeController plantRedescribeController() {
        return new PlantRedescribeController(PlantsTestContext.create(DATABASE).plantQuery(), EVENTS);
    }

    private static DomainEvents recordingEvents() {
        DomainEvents events = DomainEvents.immediate();
        events.onRequest(Request.class, REQUESTED::add);
        return events;
    }
}
