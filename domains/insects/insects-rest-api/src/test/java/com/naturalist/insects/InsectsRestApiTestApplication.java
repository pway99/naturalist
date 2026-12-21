package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * The module's controllers over the real insects queries, from the in-memory test context: no console, no app and no
 * {@code naturalist-rest-api} on this classpath, as in the reactor.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({InsectSpeciesRestController.class, InsectOrdersRestController.class})
class InsectsRestApiTestApplication {

    /** The one database the beans read, registered by the test so JUnit resets it per test. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final InsectsTestContext INSECTS = InsectsTestContext.create(DATABASE);

    @Bean
    InsectViewQuery insectViewQuery() {
        return INSECTS.insectViewQuery();
    }
}
