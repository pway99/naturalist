package com.naturalist.vertebrates;

import com.naturalist.ddd.Request;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationTestContext;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.ecology.journal.EcologyRecordingJournalQuery;
import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot test composition for {@link VertebratesController} slice tests ({@code @WebMvcTest}): the controller over the
 * in-memory catalogue, tree of life and sources, rendered through the shared {@link ConsoleSliceRenderConfiguration}.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class VertebratesControllerTestConfig {

    /** The slice's single in-memory database, registered by the slice test and wired into the bean below. */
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
    static final List<Request> REQUESTED = new CopyOnWriteArrayList<>();

    private static final DomainEvents EVENTS = recordingEvents();

    @Bean
    VertebratesController vertebratesController() {
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        return new VertebratesController(
                VertebratesTestContext.create(DATABASE).vertebrateQuery(),
                CladesTestContext.create(DATABASE).treeOfLifeQuery(),
                library.citationAssociationQuery(),
                library.citationQuery(),
                RECORDED_JOURNAL,
                IDENTIFICATION.rankPhotoQuery());
    }

    @Bean
    VertebrateRedescribeController vertebrateRedescribeController() {
        return new VertebrateRedescribeController(VertebratesTestContext.create(DATABASE).vertebrateQuery(), EVENTS);
    }

    private static DomainEvents recordingEvents() {
        DomainEvents events = DomainEvents.immediate();
        events.onRequest(Request.class, REQUESTED::add);
        return events;
    }
}
