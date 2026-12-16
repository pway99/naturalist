package com.naturalist.photos.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.photos.PhotosTestContext;
import com.naturalist.photos.TestPhotosIdentifiers;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.nio.file.Path;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The photo routes answer a full {@code image.store} bulkhead as a busy refusal, never a 500: serving a photo or a tile
 * answers an uncached 503 with {@code Retry-After}, so the browser retries the one photo rather than the page failing
 * (PL-16). Ported from the organism consoles' image routes, which {@code /photos} replaced.
 *
 * <p>The {@link Resilience} here rejects on {@code bulkhead} with the kernel {@link BulkheadFullException}, the type the
 * production Resilience4j bridge translates its vendor rejection into, so the refusal can only come from the bulkhead.
 * The photo asked for is the fixture's ownerless public catalogue pipevine, so anyone may see it and the store is
 * reached.
 */
class PhotosControllerBusyTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @TempDir
    Path imageRoot;

    /**
     * A {@link Resilience} that mirrors {@link Resilience#noOp()} for every primitive except {@code bulkhead}, whose
     * {@code execute} always throws {@link BulkheadFullException}.
     */
    private static final class RejectingBulkheadResilience implements Resilience {

        private static final Bulkhead REJECTING = new Bulkhead() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                throw new BulkheadFullException("Bulkhead full for strategy 'image.store'", "image.store");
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
            return Set.of("image.store");
        }

        @Override
        public Set<String> rateLimiterNames() {
            return Set.of();
        }
    }

    private PhotosController busyController() {
        FilesystemImageStore busyStore = new FilesystemImageStore(imageRoot, new RejectingBulkheadResilience());
        PhotosTestContext context = PhotosTestContext.create(nte, busyStore);
        return new PhotosController(context.photoQuery(), busyStore);
    }

    @Test
    void photo_isServiceUnavailable_whenTheBulkheadRejects() {
        ResponseEntity<Resource> response = busyController()
                .photo(TestPhotosIdentifiers.Photo.CataloguePipevine.id, new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isNull();
        assertThat(nte.counts().violations("PhotosController.serve.notBusy")).as("busy count").hasSize(1);
    }

    @Test
    void tile_isServiceUnavailable_whenTheBulkheadRejects() {
        ResponseEntity<Resource> response = busyController()
                .tile(TestPhotosIdentifiers.Photo.CataloguePipevine.id, new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isNull();
        assertThat(nte.counts().violations("PhotosController.serve.notBusy")).as("busy count").hasSize(1);
    }
}
