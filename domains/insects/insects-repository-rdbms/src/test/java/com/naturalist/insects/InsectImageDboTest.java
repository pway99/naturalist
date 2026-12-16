package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored photo row maps to its entity without throwing; what the row cannot say is left for the consumer to see. */
class InsectImageDboTest {

    private static final Observer observer = Observer.forClass(InsectImageDboTest.class);

    @Test
    void anUnreadableObservationLink_leavesTheImageInvalid_ratherThanUnlinked() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = row("not-a-uuid").toEntity();

        assertThat(image.observationId()).isNotNull();
        assertThat(violationsOf(image)).contains(".image.observationId");
    }

    @Test
    void noObservationLink_isAnOwnerlessCatalogPhoto() {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = row(null).toEntity();

        assertThat(image.observationId()).isNull();
        assertThat(violationsOf(image)).isEmpty();
    }

    @Test
    void aReadableObservationLink_isKept() {
        InsectObservationId linked = InsectObservationId.create();

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image =
                row(NamedValues.value(linked).toString()).toEntity();

        assertThat(image.observationId()).isEqualTo(linked);
        assertThat(violationsOf(image)).isEmpty();
    }

    private static InsectImageDbo row(String observationId) {
        InsectImageDbo row = new InsectImageDbo();
        row.id = NamedValues.value(InsectImageId.create()).toString();
        row.parentRank = "SPECIES";
        row.parentName = "battus-philenor";
        row.dateAdded = Instant.parse("2026-07-12T10:00:00Z");
        row.photoId = NamedValues.value(PhotoId.create()).toString();
        row.observationId = observationId;
        return row;
    }

    private static Set<String> violationsOf(OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(image, "image").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
