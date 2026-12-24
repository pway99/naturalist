package com.naturalist.library.site;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** The {@link ReferenceSitesController} slice over library's real query and command. No Spring Security. */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ReferenceSitesControllerTestConfig {

    /** Shared per-test-reset database; the slice test registers this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    ReferenceSitesController referenceSitesController() {
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        return new ReferenceSitesController(library.referenceSiteQuery(), library.libraryCommand());
    }
}
