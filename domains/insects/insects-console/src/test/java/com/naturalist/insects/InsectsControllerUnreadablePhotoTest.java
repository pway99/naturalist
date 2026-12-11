package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observability.Level;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InsectsController#identify} answers a photo the vision adapter cannot decode
 * ({@link UnreadableImageException}) with the same identify form and {@code 422} a photo the store refuses gets, never a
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

    CladesTestContext cladesContext = CladesTestContext.create(nte);

    private static final byte[] JPEG_BYTES = ImageFixtures.decodableJpeg();

    @TempDir
    Path imageRoot;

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
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), imageStore);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockMultipartFile image = new MockMultipartFile("image", "test.jpg", "image/jpeg", JPEG_BYTES);

        assertThat(controller.identify(image, null, null, null, null, null, request, response, new ExtendedModelMap()))
                .isEqualTo("insects/identify");
        assertThat(response.getStatus()).as("a refused image is the client's error").isEqualTo(422);

        // the edge counts nothing of its own: the adapter counted the decode where it threw
        assertThat(nte.counts().violationsUnder("InsectsController")).as("no count at the edge").isEmpty();

        // the command's cleanup catch counted the failure it rethrew, once
        assertThat(nte.counts().checks("InsectIdentificationCommandImpl.reserveStoreAndCatalogue.catalogue"))
                .filteredOn(r -> "caught".equals(r.kind()))
                .filteredOn(r -> "rethrown".equals(r.handling()))
                .filteredOn(r -> Level.ERROR.tagValue().equals(r.level()))
                .as("the command's rethrown count")
                .hasSize(1);

        assertThat(reservations.get()).as("the budget reservation stays spent").isEqualTo(1);
        try (Stream<Path> files = Files.walk(imageRoot)) {
            assertThat(files.filter(Files::isRegularFile).toList()).as("the stored upload is deleted").isEmpty();
        }
    }
}
