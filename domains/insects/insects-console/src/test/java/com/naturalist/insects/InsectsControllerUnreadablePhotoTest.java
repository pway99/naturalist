package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observability.Level;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InsectsController#identify} answers a photo the vision adapter cannot decode
 * ({@link UnreadableImageException}) with the same {@code ?error=image} a photo the store refuses gets, never a
 * 500, and counts nothing of its own: the adapter counted the failed decode where it threw (B1). The budget
 * reservation stays spent and the stored upload is deleted.
 *
 * <p>The vision service here stands in for the adapter: it throws what the adapter throws after counting
 * {@code ImageDownscaler.fit.imageDecode}.
 */
class InsectsControllerUnreadablePhotoTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    private static final byte[] JPEG_BYTES = ImageFixtures.decodableJpeg();

    @TempDir
    Path imageRoot;

    SimpleMeterRegistry meters;

    @BeforeEach
    void addMeters() {
        meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void removeMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void identify_answersTheImageError_whenVisionCannotDecodeThePhoto() throws IOException {
        VisionService unreadable = (image, tool, systemPrompt) -> {
            throw new UnreadableImageException("image does not decode: image/jpeg", new IOException("broken"));
        };
        AtomicInteger reservations = new AtomicInteger();
        IdentificationBudget counting = naturalist -> reservations.incrementAndGet();
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore, Resilience.noOp(), counting,
                unreadable, InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), libraryContext.cladeQuery(), libraryContext.glossaryTermQuery(), imageStore);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockMultipartFile image = new MockMultipartFile("image", "test.jpg", "image/jpeg", JPEG_BYTES);

        assertThat(controller.identify(image, null, null, null, null, null, request))
                .isEqualTo("redirect:/insects/identify?error=image");

        // the edge counts nothing of its own: the adapter counted the decode where it threw (meters other tests
        // registered on the global registry show up here at zero, so only a count above zero is one)
        List<String> edgeCounts = meters.find("naturalist.invariant.check")
                .tag("outcome", "violated")
                .counters().stream()
                .filter(counter -> counter.count() > 0)
                .map(Meter::getId)
                .map(id -> id.getTag("name"))
                .filter(name -> name.startsWith("InsectsController."))
                .toList();
        assertThat(edgeCounts).as("no count at the edge").isEmpty();

        // the command's cleanup catch counted the failure it rethrew, once
        Counter catalogue = meters.find("naturalist.invariant.check")
                .tag("name", "InsectIdentificationCommandImpl.reserveStoreAndCatalogue.catalogue")
                .tag("kind", "caught")
                .tag("handling", "rethrown")
                .tag("level", Level.ERROR.tagValue())
                .counter();
        assertThat(catalogue).as("the command's rethrown count").isNotNull();
        assertThat(catalogue.count()).as("the command's rethrown count").isEqualTo(1.0);

        assertThat(reservations.get()).as("the budget reservation stays spent").isEqualTo(1);
        try (Stream<Path> files = Files.walk(imageRoot)) {
            assertThat(files.filter(Files::isRegularFile).toList()).as("the stored upload is deleted").isEmpty();
        }
    }
}
