package com.naturalist.garden;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.zone.ZoneTestContext;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot test composition for {@link GardenController} slice tests ({@code @WebMvcTest}): the controller wired
 * from {@link GardenTestContext} over one per-test-reset database, and the shared
 * {@link ConsoleSliceRenderConfiguration}, which converts path variables as the app does. No
 * {@code DomainServiceScan}, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class GardenControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    @Bean
    GardenController gardenController() {
        GardenTestContext context = GardenTestContext.create(DATABASE);
        return new GardenController(context.plantingQuery(), context.plantedZoneQuery(),
                ZoneTestContext.create(DATABASE).zoneQuery());
    }
}
