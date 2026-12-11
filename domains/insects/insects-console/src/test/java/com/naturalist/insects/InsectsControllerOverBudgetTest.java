package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.LibraryTestContext;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.BudgetExceededException;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.usage.LimitKind;
import com.naturalist.vision.NoOpVisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InsectsController#identify} must turn the
 * {@link com.naturalist.identification.IdentificationRefused} (reason
 * {@code BUDGET_EXHAUSTED}, detail the {@link LimitKind} name) that
 * {@code insectCommand.identification()} ({@link InsectIdentificationCommandImpl#identify})
 * raises when its {@link IdentificationBudget} throws {@link BudgetExceededException} into a
 * friendly redirect rather than a raw 500 —
 * this console has no flash-attribute / {@code @ControllerAdvice} infrastructure,
 * so the over-budget signal travels the same way every other message on this
 * page does: a query parameter on the {@code redirect:} target
 * (see {@code identify.jte}'s {@code limit} param).
 *
 * <p>The budget gate no longer lives in the controller: it is the command's second step
 * (after the rate gate, before the image store, vision, authority, or any DB write), wired
 * from the {@link IdentificationBudget} handed to
 * {@link InsectsTestContext#create(com.naturalist.data.NaturalistDatabase,
 * com.naturalist.observation.ImageStore, Resilience, IdentificationBudget,
 * com.naturalist.vision.VisionService, com.naturalist.authority.ExternalAuthority)}. A
 * throwing {@link IdentificationBudget} therefore lets every other collaborator stay a real,
 * un-exercised implementation from {@link InsectsTestContext} /
 * {@link LibraryTestContext} — nothing else needs stubbing.
 */
class InsectsControllerOverBudgetTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext libraryContext = LibraryTestContext.create(nte);

    CladesTestContext cladesContext = CladesTestContext.create(nte);

    // Minimal valid JPEG (magic bytes, padded to the 12 bytes ImageUpload sniffs) --
    // a valid upload, so the refusal can only come from the budget.
    private static final byte[] JPEG_BYTES = ImageFixtures.decodableJpeg();

    @TempDir
    Path imageRoot;

    private static final IdentificationBudget EXCEEDED_BUDGET = naturalist -> {
        throw new BudgetExceededException(LimitKind.MONTHLY, Instant.parse("2026-09-01T00:00:00Z"));
    };

    private InsectsController controller() {
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore,
                Resilience.noOp(),
                EXCEEDED_BUDGET,
                new NoOpVisionService(),      // never called; budget.reserve() throws first
                InsectsTestContext.noOpAuthority()); // never called; budget.reserve() throws first
        return new InsectsController(
                context.insectQuery(),
                context.insectViewQuery(),
                context.insectCommand(),
                cladesContext.treeOfLifeQuery(),
                libraryContext.glossaryTermQuery(),
                imageStore);
    }

    @Test
    void identify_redirectsWithLimitParam_whenBudgetExceeded() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockMultipartFile image = new MockMultipartFile("image", "test.jpg", "image/jpeg", JPEG_BYTES);

        String view = controller().identify(image, null, null, null, null, null, request, response, new ExtendedModelMap());

        assertThat(view).isEqualTo("redirect:/insects/identify?limit=MONTHLY");
    }

    /**
     * A photo the store refuses after the header check (its body does not decode) is answered with the identify form and {@code 422}, and
     * the identification is never charged: the store runs before the budget.
     */
    @Test
    void identify_chargesNothing_whenTheStoreRefusesThePhoto() throws IOException {
        AtomicInteger reservations = new AtomicInteger();
        IdentificationBudget counting = naturalist -> reservations.incrementAndGet();
        FilesystemImageStore imageStore = new FilesystemImageStore(imageRoot, Resilience.noOp());
        InsectsTestContext context = InsectsTestContext.create(nte, imageStore, Resilience.noOp(), counting,
                new NoOpVisionService(), InsectsTestContext.noOpAuthority());
        InsectsController controller = new InsectsController(context.insectQuery(), context.insectViewQuery(),
                context.insectCommand(), cladesContext.treeOfLifeQuery(), libraryContext.glossaryTermQuery(), imageStore);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute("naturalist.currentNaturalistName", "pat-way");
        MockMultipartFile image = new MockMultipartFile("image", "corrupt.png", "image/png", ImageFixtures.corruptBodyPng());

        assertThat(controller.identify(image, null, null, null, null, null, request, response, new ExtendedModelMap()))
                .isEqualTo("insects/identify");
        assertThat(response.getStatus()).as("a refused image is the client's error").isEqualTo(422);
        assertThat(reservations.get()).as("the budget is never charged").isZero();
    }

}
