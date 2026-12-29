package com.naturalist.vertebrates;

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

    @Bean
    VertebratesController vertebratesController() {
        LibraryTestContext library = LibraryTestContext.create(DATABASE);
        return new VertebratesController(
                VertebratesTestContext.create(DATABASE).vertebrateQuery(),
                CladesTestContext.create(DATABASE).treeOfLifeQuery(),
                library.citationAssociationQuery(),
                library.citationQuery());
    }
}
