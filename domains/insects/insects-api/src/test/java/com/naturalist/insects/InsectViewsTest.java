package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectViewsTest {
    private static final Observer observer = Observer.forClass(InsectViewsTest.class);

    /** A version 4 UUID, which no id of ours has. */
    private static final UUID NOT_VERSION_7 = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");

    @Test
    void viewer_rejectsObservationKeyedByForeignImage() {
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                InsectObservationId.create(), NaturalistName.of("pat"), InsectSpeciesName.of("battus-philenor"),
                Instant.parse("2026-07-01T12:00:00Z"), null, null, null, null);
        InsectViews.Viewer viewer = InsectViews.Viewer.of(
                true, InsectEntityCollections.ImageCollection.empty(), Map.of(InsectImageId.create(), observation));

        assertThatThrownBy(() -> observer.forMethod("viewer_rejectsObservationKeyedByForeignImage").observable(viewer, "viewer").throwWhenInvalid())
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void viewer_observationUnderAnInvalidImageIdIsAViolation() {
        InsectViews.Viewer viewer = InsectViews.Viewer.of(true, null,
                Collections.singletonMap(InsectImageId.of(NOT_VERSION_7), null));

        assertThat(observer.forMethod("viewer_observationUnderAnInvalidImageIdIsAViolation").observable(viewer, "viewer")
                .violationNames())
                .extracting(name -> name.substring(name.indexOf(".viewer.")))
                .containsExactlyInAnyOrder(".viewer.ownImages", ".viewer.ownObservationByImage.image",
                        ".viewer.ownObservationByImage.observation");
    }

    @Test
    void viewer_anonymousIsValid() {
        assertThat(observer.forMethod("viewer_anonymousIsValid").observable(InsectViews.Viewer.anonymous(), "viewer").violations()).isEmpty();
    }

    @Test
    void viewer_unansweredIsValidAndNotAnswered() {
        InsectViews.Viewer viewer = InsectViews.Viewer.unanswered();

        assertThat(observer.forMethod("viewer_unansweredIsValidAndNotAnswered").observable(viewer, "viewer").violations()).isEmpty();
        assertThat(viewer.isAnswered()).isFalse();
        assertThat(InsectViews.Viewer.anonymous().isAnswered()).isTrue();
    }

    @Test
    void viewer_unansweredCannotClaimACollection() {
        InsectViews.Viewer viewer = new InsectViews.Viewer(
                true, InsectEntityCollections.ImageCollection.empty(), Map.of(), false);

        assertThatThrownBy(() -> observer.forMethod("viewer_unansweredCannotClaimACollection").observable(viewer, "viewer").throwWhenInvalid())
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("unansweredHasNothing");
    }
}
