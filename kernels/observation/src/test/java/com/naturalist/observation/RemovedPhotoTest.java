package com.naturalist.observation;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImageTest.FakeGenusName;
import com.naturalist.observation.OrganismImageTest.FakeImageId;
import com.naturalist.observation.OrganismImageTest.FakeObsId;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RemovedPhotoTest {

    private static final Observer observer = Observer.forClass(RemovedPhotoTest.class);

    private static final FakeObsId UNDER = FakeObsId.create();

    private static RemovedPhoto<FakeImageId, FakeObsId, FakeGenusName> removing(FakeObsId observation) {
        return new RemovedPhoto<>(
                List.of(new OrganismImage<>(FakeImageId.create(), new FakeGenusName("salvia"),
                        Instant.parse("2026-08-19T00:00:00Z"), PhotoId.create(), UNDER)),
                Set.of(observation));
    }

    @Test
    void anObservationARemovedImageSatUnder_isNoViolation() {
        MethodObserver methodObserver = observer.forMethod("anObservationARemovedImageSatUnder_isNoViolation");

        InvariantObservation result = methodObserver.state(s -> s
                .aggregate(removing(UNDER), "removed"));

        // the fake subject is not a real identifier, so only the cross-entity rule is asserted absent
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .doesNotContain(".removed.observationsUnderImages");
    }

    @Test
    void anObservationNoRemovedImageSatUnder_isViolation() {
        MethodObserver methodObserver = observer.forMethod("anObservationNoRemovedImageSatUnder_isViolation");

        InvariantObservation result = methodObserver.state(s -> s
                .aggregate(removing(FakeObsId.create()), "removed"));

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".removed.observationsUnderImages");
    }

    @Test
    void imagesOfOnePhotoOnOneRank_isNoViolation() {
        PhotoId photo = PhotoId.create();

        assertThat(violations("imagesOfOnePhotoOnOneRank_isNoViolation",
                image("salvia", photo), image("salvia", photo)))
                .doesNotContain(".removed.imagesOfOnePhoto");
    }

    @Test
    void imagesOfTwoPhotos_isViolation() {
        assertThat(violations("imagesOfTwoPhotos_isViolation",
                image("salvia", PhotoId.create()), image("salvia", PhotoId.create())))
                .contains(".removed.imagesOfOnePhoto");
    }

    @Test
    void imagesOnTwoRanks_isViolation() {
        PhotoId photo = PhotoId.create();

        assertThat(violations("imagesOnTwoRanks_isViolation",
                image("salvia", photo), image("bagrada", photo)))
                .contains(".removed.imagesOfOnePhoto");
    }

    private static OrganismImage<FakeImageId, FakeObsId, FakeGenusName> image(String genus, PhotoId photo) {
        return new OrganismImage<>(FakeImageId.create(), new FakeGenusName(genus),
                Instant.parse("2026-08-19T00:00:00Z"), photo, UNDER);
    }

    @SafeVarargs
    private static Set<String> violations(String method,
                                          OrganismImage<FakeImageId, FakeObsId, FakeGenusName>... images) {
        MethodObserver methodObserver = observer.forMethod(method);
        return methodObserver.state(s -> s
                .aggregate(new RemovedPhoto<>(List.of(images), Set.of(UNDER)), "removed"))
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
