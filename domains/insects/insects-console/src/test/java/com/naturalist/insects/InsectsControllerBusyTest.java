package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.NoOpVisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The insects pages answer a full bulkhead as a busy refusal, never a 500: serving a photo or a tile answers an
 * uncached 503, and adding a photo redirects with {@code ?error=busy}.
 *
 * <p>The {@link Resilience} here rejects on {@code bulkhead} with the kernel
 * {@link BulkheadFullException} -- the type the production Resilience4j bridge translates
 * its vendor rejection into -- so the refusal can only come from the bulkhead.
 */
class InsectsControllerBusyTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    CladesTestContext cladesContext = CladesTestContext.create(nte);

    // Minimal valid JPEG (magic bytes, padded to the 12 bytes ImageUpload sniffs) --
    // a valid upload, so the refusal can only come from the bulkhead.
    private static final byte[] JPEG_BYTES = ImageFixtures.decodableJpeg();

    @TempDir
    Path imageRoot;

    /**
     * A {@link Resilience} that mirrors {@link Resilience#noOp()} for every primitive except
     * {@code bulkhead}, whose {@code execute} always throws {@link BulkheadFullException}.
     */
    private static final class RejectingBulkheadResilience implements Resilience {

        private static final Bulkhead REJECTING = new Bulkhead() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                throw new BulkheadFullException(
                        "Bulkhead full for strategy 'vision.identification'",
                        "vision.identification");
            }

            @Override
            public void execute(Runnable runnable) {
                execute(() -> {
                    runnable.run();
                    return null;
                });
            }
        };

        @Override
        public Retry retry(String name) {
            return Resilience.noOp().retry(name);
        }

        @Override
        public Timeout timeout(String name) {
            return Resilience.noOp().timeout(name);
        }

        @Override
        public CircuitBreaker circuitBreaker(String name) {
            return Resilience.noOp().circuitBreaker(name);
        }

        @Override
        public Bulkhead bulkhead(String name) {
            return REJECTING;
        }

        @Override
        public RateLimiter rateLimiter(String name) {
            return Resilience.noOp().rateLimiter(name);
        }

        @Override
        public Set<String> retryNames() {
            return Set.of();
        }

        @Override
        public Set<String> timeoutNames() {
            return Set.of();
        }

        @Override
        public Set<String> circuitBreakerNames() {
            return Set.of();
        }

        @Override
        public Set<String> bulkheadNames() {
            return Set.of("vision.identification");
        }

        @Override
        public Set<String> rateLimiterNames() {
            return Set.of();
        }
    }

    /**
     * {@link InsectsController#image} answers a full {@code image.store} bulkhead with an uncached 503
     * and {@code Retry-After}, never a 500 or a cached failure (PL-16).
     */
    @Test
    void image_isServiceUnavailable_whenTheBulkheadRejects() {
        FilesystemImageStore busyStore = new FilesystemImageStore(imageRoot, new RejectingBulkheadResilience());
        InsectsTestContext context = InsectsTestContext.create(nte, busyStore, Resilience.noOp(), IdentificationBudget.noOp(),
                new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), busyStore);

        ResponseEntity<Resource> response = controller.image(FileName.of("anything.jpg"));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isNull();
        assertThat(nte.counts().violations("InsectsController.serve.notBusy")).as("busy count").hasSize(1);
    }

    /**
     * {@link InsectsController#tile} answers a full {@code image.store} bulkhead with an uncached 503
     * and {@code Retry-After}, never a 500, a cached failure or a fallback to the full photo.
     */
    @Test
    void tile_isServiceUnavailable_whenTheBulkheadRejects() {
        FilesystemImageStore busyStore = new FilesystemImageStore(imageRoot, new RejectingBulkheadResilience());
        InsectsTestContext context = InsectsTestContext.create(nte, busyStore, Resilience.noOp(), IdentificationBudget.noOp(),
                new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), busyStore);

        ResponseEntity<Resource> response = controller.tile(FileName.of("anything.jpg"));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isNull();
        assertThat(nte.counts().violations("InsectsController.serve.notBusy")).as("busy count").hasSize(1);
    }

    /**
     * {@link InsectsController#addImage} answers a full {@code image.store.write} bulkhead with {@code ?error=busy} --
     * the species page has no busy message of its own, so this is a new one -- never a 500, and nothing is stored.
     */
    @Test
    void addImage_redirectsWithErrorBusy_whenTheStoreHasNoWritePermit() throws IOException {
        FilesystemImageStore busyStore = new FilesystemImageStore(imageRoot, new RejectingBulkheadResilience());
        InsectsTestContext context = InsectsTestContext.create(nte, busyStore, Resilience.noOp(), IdentificationBudget.noOp(),
                new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), busyStore);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockMultipartFile image = new MockMultipartFile("image", "test.jpg", "image/jpeg", JPEG_BYTES);

        assertThat(controller.addImage(InsectSpeciesName.of("battus-philenor"), image, null, null, null, null, request,
                new MockHttpServletResponse(), new ExtendedModelMap()))
                .isEqualTo("redirect:/insects/battus-philenor?error=busy");
        try (Stream<Path> files = Files.walk(imageRoot)) {
            assertThat(files.filter(Files::isRegularFile).toList()).as("nothing is stored").isEmpty();
        }
    }
}
