package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolTestContext;
import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot test composition for {@link EolController} slice tests ({@code @WebMvcTest}): the controller wired from
 * {@link EolTestContext}, and the tree of life from {@link CladesTestContext}, over one per-test-reset database holding the EOL seed slice, and the shared
 * {@link ConsoleSliceRenderConfiguration}, which converts path variables as the app does. No
 * {@code DomainServiceScan}, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class EolControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    EolController eolController() {
        EolTestContext context = EolTestContext.create(DATABASE);
        return new EolController(context.hierarchy(), context.traits(),
                CladesTestContext.create(DATABASE).treeOfLifeQuery());
    }
}
