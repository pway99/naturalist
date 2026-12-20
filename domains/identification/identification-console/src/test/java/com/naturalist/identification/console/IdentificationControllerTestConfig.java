package com.naturalist.identification.console;

import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.journal.EcologyRecordingJournalCommand;
import com.naturalist.ecology.journal.EcologyTestContext;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;

/**
 * Spring Boot test composition for {@link IdentificationController} slice tests ({@code @WebMvcTest}): the
 * controller over the real journal of the ecology test context, rendered through the shared
 * {@link ConsoleSliceRenderConfiguration}. No model is asked: the worker that would ask it is not part of the journal's
 * commands, and recording what it answers is covered in ecology-core.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class IdentificationControllerTestConfig {

    /** The slice's one in-memory database and its Observer counts; registered by the slice test, so it resets per test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    /** The one image store the page and the journal share, as in the app; recovered before each test. */
    static final ImageStoreMock IMAGE_STORE = new ImageStoreMock();

    /** The real journal. Its catalogue is empty: a photo from the identify page names no participant. */
    static final EcologyTestContext ECOLOGY = EcologyTestContext.create(DATABASE, IMAGE_STORE,
            CatalogAssembly.from(List.of()));

    /** The journal's commands as the page reaches them: the identify page submits, and runs no other. */
    static final EcologyRecordingJournalCommand JOURNAL =
            ECOLOGY.recordingJournalCommand("sightings.recordIdentified");

    @Bean
    IdentificationController identificationController() {
        return new IdentificationController(JOURNAL, IMAGE_STORE);
    }
}
