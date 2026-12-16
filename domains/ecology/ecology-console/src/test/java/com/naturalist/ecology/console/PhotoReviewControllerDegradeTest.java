package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.PhotoReview;
import com.naturalist.ecology.journal.PhotoReviewCommand;
import com.naturalist.ecology.journal.PhotoReviewQuery;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCounts;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ConcurrentModel;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The review queue keeps answering when a review it is handed fails its rules: it leaves it out, or words around it. */
class PhotoReviewControllerDegradeTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final PhotoReview VALID = new PhotoReview(SightingPhotoId.create(), PhotoId.create(),
            JournalControllerTestConfig.BORAGE, Instant.parse("2026-06-01T10:00:00Z"),
            TestEcologyIdentifiers.Naturalists.Patrick.name, null);
    /** No naturalist: a review that fails its rules. */
    private static final PhotoReview INVALID = new PhotoReview(SightingPhotoId.create(), PhotoId.create(),
            JournalControllerTestConfig.HONEY_BEE, Instant.parse("2026-06-02T10:00:00Z"), null, null);

    private static PhotoReviewController controller(PhotoReviewQuery query, PhotoReviewCommand command) {
        return new PhotoReviewController(query, command, JournalControllerTestConfig.ECOLOGY.photoQuery(),
                JournalControllerTestConfig.IMAGE_STORE);
    }

    private static PhotoReviewQuery pendingOf(List<PhotoReview> reviews) {
        return new PhotoReviewQuery() {
            @Override
            public Page<PhotoReview> pending(PageRequest request) {
                return new Page<>(reviews, 0, request.pageSize(), 0, false);
            }

            @Override
            public Optional<PhotoReview> pending(SightingPhotoId id) {
                return reviews.stream().filter(review -> id.equals(review.id())).findFirst();
            }
        };
    }

    private static PhotoReviewCommand approving(PhotoReview answer) {
        return new PhotoReviewCommand() {
            @Override
            public PhotoReview approve(SightingPhotoId photo) {
                return answer;
            }

            @Override
            public PhotoReview returnWithNote(SightingPhotoId photo, String note) {
                return answer;
            }
        };
    }

    @Test
    void photoReviews_leavesOutAnInvalidReview_andCountsIt() {
        PhotoReviewController controller = controller(pendingOf(List.of(VALID, INVALID)), approving(VALID));
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.photoReviews(0, new MockHttpServletRequest(), model);

        assertThat(view).isEqualTo("ecology/photoReviews");
        assertThat(model.getAttribute("rows")).asInstanceOf(InstanceOfAssertFactories.list(JournalViews.ReviewRow.class))
                .singleElement()
                .satisfies(row -> assertThat(row.subject()).isEqualTo("borago officinalis"));
        assertThat(counts.violationsUnder("PhotoReviewController.photoReviews.review")).hasSize(1);
    }

    @Test
    void approve_anInvalidAnswer_saysSharedWithoutNamingTheOrganism_andCountsIt() {
        PhotoReviewController controller = controller(pendingOf(List.of()), approving(INVALID));
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = controller.approve(INVALID.id(), redirect);

        assertThat(view).isEqualTo("redirect:/admin/photo-reviews");
        assertThat(redirect.getFlashAttributes().get("notice")).isEqualTo("Shared on its organism's page.");
        assertThat(counts.violationsUnder("PhotoReviewController.approve.approved")).hasSize(1);
    }

    @Test
    void returnWithNote_anInvalidAnswer_saysReturnedWithoutNamingTheNaturalist_andCountsIt() {
        PhotoReviewController controller = controller(pendingOf(List.of()), approving(INVALID));
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = controller.returnWithNote(INVALID.id(), "Out of focus.", redirect);

        assertThat(view).isEqualTo("redirect:/admin/photo-reviews");
        assertThat(redirect.getFlashAttributes().get("notice")).isEqualTo("Returned to its naturalist with your note.");
        assertThat(counts.violationsUnder("PhotoReviewController.returnWithNote.returned")).hasSize(1);
    }

    @Test
    void image_ofAnInvalidReview_isNotFound_andCounted() {
        PhotoReviewController controller = controller(pendingOf(List.of(INVALID)), approving(INVALID));

        ResponseEntity<Resource> response = controller.image(INVALID.id());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(counts.violationsUnder("PhotoReviewController.image.review")).hasSize(1);
    }
}
