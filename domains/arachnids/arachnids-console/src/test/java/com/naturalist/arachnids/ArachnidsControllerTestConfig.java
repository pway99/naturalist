package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.TestGraph;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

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

    /** A per-JVM temp directory the slice's {@link #IMAGE_STORE} writes under. */
    static final Path IMAGE_ROOT = createImageRoot();

    /** The controller's ImageStore, exposed so a slice test can store a photo and then request it. */
    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    /** The journal the rank pages read the signed-in naturalist's own sightings from: a test puts them here. */
    static final ArachnidsJournalQueryFake JOURNAL = new ArachnidsJournalQueryFake();

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("arachnids-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    ArachnidsController arachnidsController() {
        TestGraph arachnids = TestGraph.create(DATABASE);
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        CladesTestContext clades = CladesTestContext.create(DATABASE);
        return new ArachnidsController(
                arachnids.get(ArachnidQuery.class),
                clades.treeOfLifeQuery(),
                IMAGE_STORE,
                JOURNAL);
    }
}
