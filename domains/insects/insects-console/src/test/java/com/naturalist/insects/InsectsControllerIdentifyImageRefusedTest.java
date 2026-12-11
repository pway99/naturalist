package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.NoOpVisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.ui.ExtendedModelMap;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InsectsController#identify} answers every image it refuses (a format it does not take, a header the store
 * cannot use, a body that does not decode) with the identify form and {@code 422}, never a redirect, so the request
 * metric's {@code uri} and {@code status} show which edge a bad image came through (J2). Nothing is stored and the
 * budget is never charged.
 *
 * <p>The controller is called directly, not through MockMvc: {@code identify.jte} takes a Spring Security
 * {@code CsrfToken}, which this module's test classpath does not carry, so the page cannot be rendered here. The
 * rendered notice is covered app-level ({@code InsectsRouteSecurityWebMvcTest}).
 */
class InsectsControllerIdentifyImageRefusedTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    CladesTestContext cladesContext = CladesTestContext.create(nte);

    @TempDir
    Path imageRoot;

    @Test
    void identify_answers422_whenTheFormatIsUnsupported() throws IOException {
        assertRefused(new MockMultipartFile("image", "photo.heic", "image/heic",
                "not a photo this site takes".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void identify_answers422_whenThePhotoIsUnstorable() throws IOException {
        assertRefused(new MockMultipartFile("image", "bomb.png", "image/png", pixelBomb()));
    }

    @Test
    void identify_answers422_whenThePhotoBodyDoesNotDecode() throws IOException {
        assertRefused(new MockMultipartFile("image", "corrupt.png", "image/png", ImageFixtures.corruptBodyPng()));
    }

    private void assertRefused(MockMultipartFile image) throws IOException {
        AtomicInteger reservations = new AtomicInteger();
        IdentificationBudget counting = naturalist -> reservations.incrementAndGet();
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore, Resilience.noOp(), counting,
                new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), imageStore);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.identify(image, null, null, null, null, null, request, response, model))
                .isEqualTo("insects/identify");
        assertThat(response.getStatus()).as("a refused image is the client's error").isEqualTo(422);
        assertThat(model.get("imageError")).as("the form shows the image error").isEqualTo(true);
        assertThat(storedFiles()).as("nothing is stored").isZero();
        assertThat(reservations.get()).as("the budget is never charged").isZero();
    }

    /** A well-formed PNG whose header declares 50000 x 50000 pixels: a valid upload the store cannot use. */
    private static byte[] pixelBomb() {
        byte[] header = ByteBuffer.allocate(13).putInt(50_000).putInt(50_000).put((byte) 8).put((byte) 2)
                .put((byte) 0).put((byte) 0).put((byte) 0).array();
        return ImageFixtures.png(ImageFixtures.chunk("IHDR", header), ImageFixtures.idat(), ImageFixtures.iend());
    }

    private long storedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(imageRoot)) {
            return walk.filter(Files::isRegularFile).count();
        }
    }
}
