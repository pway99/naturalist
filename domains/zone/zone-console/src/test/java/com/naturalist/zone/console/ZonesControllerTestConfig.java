package com.naturalist.zone.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.naturalist.NaturalistsTestContext;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import com.naturalist.zone.ZoneTestContext;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * Spring Boot test composition for {@link ZonesController} slice tests ({@code @WebMvcTest}): the controller wired
 * from the in-memory {@link ZoneTestContext} and {@link NaturalistsTestContext} (owners' handles) over one
 * per-test-reset database, one real image store over a temporary directory, and the shared
 * {@link ConsoleSliceRenderConfiguration}. No scan, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class ZonesControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final Path IMAGE_ROOT = createImageRoot();
    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(IMAGE_ROOT, Resilience.noOp());

    static final ZoneTestContext ZONES = ZoneTestContext.create(DATABASE, IMAGE_STORE);
    static final NaturalistsTestContext NATURALISTS = NaturalistsTestContext.create(DATABASE);

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("zone-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    ZonesController zonesController() {
        return new ZonesController(ZONES.zoneQuery(), ZONES.zoneCommand(), NATURALISTS.naturalistQuery(), IMAGE_STORE);
    }

    @Bean
    ZoneUploadAdvice zoneUploadAdvice() {
        return new ZoneUploadAdvice();
    }
}
