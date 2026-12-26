package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.Request;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationTestContext;
import com.naturalist.identification.RankPhotoQuery;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.context.TestGraph;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Spring Boot test composition for {@link ArachnidsController} slice tests ({@code @WebMvcTest}): the
 * controller wired from the in-memory arachnids graph and the library's clade read model, rendered through
 * the shared {@link ConsoleSliceRenderConfiguration}.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ArachnidsControllerTestConfig {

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
    ArachnidsController arachnidsController() {
        return controller(IDENTIFICATION.rankPhotoQuery());
    }

    /** The controller under test, asking {@code rankPhotoQuery} which photos the viewer may move. */
    static ArachnidsController controller(RankPhotoQuery rankPhotoQuery) {
        TestGraph arachnids = TestGraph.create(DATABASE);
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new ArachnidsController(
                arachnids.get(ArachnidQuery.class),
                clades.treeOfLifeQuery(),
                RECORDED_JOURNAL,
                rankPhotoQuery);
    }

    @Bean
    ArachnidRedescribeController arachnidRedescribeController() {
        return new ArachnidRedescribeController(TestGraph.create(DATABASE).get(ArachnidQuery.class), EVENTS);
    }

    private static DomainEvents recordingEvents() {
        DomainEvents events = DomainEvents.immediate();
        events.onRequest(Request.class, REQUESTED::add);
        return events;
    }
}
