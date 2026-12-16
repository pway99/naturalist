package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.context.TestGraph;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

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

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final ArachnidsJournalQueryFake JOURNAL = new ArachnidsJournalQueryFake();

    @Bean
    ArachnidsController arachnidsController() {
        TestGraph arachnids = TestGraph.create(DATABASE);
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new ArachnidsController(
                arachnids.get(ArachnidQuery.class),
                clades.treeOfLifeQuery(),
                JOURNAL);
    }
}
