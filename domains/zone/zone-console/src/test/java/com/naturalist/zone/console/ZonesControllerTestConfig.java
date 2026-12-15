package com.naturalist.zone.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.zone.ZoneTestContext;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot test composition for {@link ZonesController} slice tests ({@code @WebMvcTest}): the controller wired
 * from the in-memory {@link ZoneTestContext} over one per-test-reset database, a fake naturalists query for owners'
 * handles, and the shared {@link ConsoleSliceRenderConfiguration}. No scan, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ZonesControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final ZoneTestContext ZONES = ZoneTestContext.create(DATABASE);

    @Bean
    ZonesController zonesController() {
        return new ZonesController(ZONES.zoneQuery(), ZONES.zoneCommand(), new FakeNaturalistQuery());
    }
}
