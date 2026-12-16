package com.naturalist.photos.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.photos.PhotosTestContext;
import com.naturalist.resilience.Resilience;
import com.naturalist.spring.console.ConsoleSliceRenderConfiguration;
import com.naturalist.test.TestDirectories;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * Spring Boot test composition for {@link PhotosController} slice tests ({@code @WebMvcTest}): the controller wired
 * from the in-memory {@link PhotosTestContext} over one per-test-reset database and one real image store over a
 * temporary directory, and the shared {@link ConsoleSliceRenderConfiguration} for its path-variable conversion (the
 * controller renders no template). No scan, no Spring Security.
 */
@SpringBootConfiguration
@Import(ConsoleSliceRenderConfiguration.class)
class PhotosControllerTestConfig {

    /** Shared per-test-reset database; the slice tests {@code @RegisterExtension} this instance. */
    static final NaturalistTestExtension DATABASE = NaturalistTestExtension.create();

    static final FilesystemImageStore IMAGE_STORE = new FilesystemImageStore(createImageRoot(), Resilience.noOp());

    static final PhotosTestContext PHOTOS = PhotosTestContext.create(DATABASE, IMAGE_STORE);

    private static Path createImageRoot() {
        try {
            return TestDirectories.create("photos-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    PhotosController photosController() {
        return new PhotosController(PHOTOS.photoQuery(), IMAGE_STORE);
    }
}
