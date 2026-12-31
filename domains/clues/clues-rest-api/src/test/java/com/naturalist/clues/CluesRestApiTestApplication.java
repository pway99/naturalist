package com.naturalist.clues;

import com.naturalist.catalog.AppRefLinker;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.data.NaturalistTestExtension;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * The module's controller over the real clues, from the in-memory test context: no console, no app and no
 * {@code naturalist-rest-api} on this classpath, as in the reactor. The links are this test's own: the app has a page for
 * an insect, and the console one for every entry.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(CluesRestController.class)
class CluesRestApiTestApplication {

    /** The one database the beans read, registered by the test so JUnit resets it per test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    ClueQuery clueQuery() {
        return CluesTestContext.create(DATABASE).clueQuery();
    }

    @Bean
    EntityRefLinker consoleLinker() {
        return ref -> "/" + ref.domain().value() + "/" + ref.displayLabel();
    }

    @Bean
    AppRefLinker appLinker() {
        return ref -> "insects".equals(ref.domain().value()) ? "/app/insects/" + ref.displayLabel() : null;
    }
}
