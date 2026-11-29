package com.naturalist.insects;

import com.naturalist.data.FileName;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

class PhotoAdditionTest {

    private static final Observer observer = Observer.forClass(PhotoAdditionTest.class);
    private static final InsectSpeciesName SPECIES_NAME = InsectSpeciesName.of("vanessa-cardui");
    private static final InsectObservationId OBSERVATION_ID = InsectObservationId.create();

    @Test
    void validWithObservation_hasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("validWithObservation_hasNoViolations");
        PhotoAddition addition = new PhotoAddition(image(OBSERVATION_ID), observation());

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void validWithoutObservation_hasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("validWithoutObservation_hasNoViolations");
        PhotoAddition addition = new PhotoAddition(image(null), null);

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullImageReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullImageReportsViolation");
        PhotoAddition addition = new PhotoAddition(null, observation());

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".photoAddition.image");
    }

    @Test
    void mismatchedObservationIdReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("mismatchedObservationIdReportsViolation");
        InsectObservationId differentObsId = InsectObservationId.create();
        PhotoAddition addition = new PhotoAddition(image(differentObsId), observation());

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".photoAddition.imageObservationIdMatchesObservation");
    }

    @Test
    void imageWithObservationIdButNoObservationReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("imageWithObservationIdButNoObservationReportsViolation");
        PhotoAddition addition = new PhotoAddition(image(OBSERVATION_ID), null);

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".photoAddition.imageObservationIdMatchesObservation");
    }

    @Test
    void mismatchedSubjectReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("mismatchedSubjectReportsViolation");
        OrganismObservation<InsectObservationId, InsectRankName> wrongSubject = new OrganismObservation<InsectObservationId, InsectRankName>(
                OBSERVATION_ID,
                NaturalistName.of("pat"),
                InsectSpeciesName.of("wrong-species"),
                Instant.now(),
                null, null, null, null);
        PhotoAddition addition = new PhotoAddition(image(OBSERVATION_ID), wrongSubject);

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".photoAddition.observationSubjectMatchesImageParent");
    }

    @Test
    void genusRankImage_validWithObservation() {
        MethodObserver methodObserver = observer.forMethod("genusRankImage_validWithObservation");
        InsectGenusName genusName = InsectGenusName.of("vanessa");
        InsectObservationId obsId = InsectObservationId.create();
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> genusImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), genusName, Instant.now(),
                FileName.of("IMG_GENUS.jpg"), obsId);
        OrganismObservation<InsectObservationId, InsectRankName> genusObservation = new OrganismObservation<InsectObservationId, InsectRankName>(
                obsId, NaturalistName.of("pat"), genusName,
                Instant.now(), null, null, null, null);
        PhotoAddition addition = new PhotoAddition(genusImage, genusObservation);

        InvariantObservation result = methodObserver.observable(addition, "photoAddition");

        assertThat(result.violations()).isEmpty();
    }

    // ----- fixtures -----

    private static OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image(InsectObservationId observationId) {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), SPECIES_NAME, Instant.now(),
                FileName.of("IMG_0001.jpg"), observationId);
    }

    private static OrganismObservation<InsectObservationId, InsectRankName> observation() {
        return new OrganismObservation<InsectObservationId, InsectRankName>(
                OBSERVATION_ID, NaturalistName.of("pat"), SPECIES_NAME,
                Instant.now(), null, null, null, null);
    }
}
