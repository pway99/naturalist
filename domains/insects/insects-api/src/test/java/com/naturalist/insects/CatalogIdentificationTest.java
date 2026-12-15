package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.data.FileName;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicClassification;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

class CatalogIdentificationTest {

    private static final Observer observer = Observer.forClass(CatalogIdentificationTest.class);

    @Test
    void validCatalogIdentificationHasNoViolations() {
        MethodObserver methodObserver = observer.forMethod("validCatalogIdentificationHasNoViolations");
        CatalogIdentification id = validCatalogIdentification();

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullIdentifiedEntityReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullIdentifiedEntityReportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                null, taxonomy(), image(), observation(), List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.identifiedEntity");
    }

    @Test
    void nullTaxonomyReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullTaxonomyReportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), null, image(), observation(),
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.taxonomy");
    }

    @Test
    void nameOnly_noImageAndNoObservation_isValid() {
        MethodObserver methodObserver = observer.forMethod("nameOnly_noImageAndNoObservation_isValid");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), null, null,
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aggregate_observationWithoutImage_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_observationWithoutImage_isInvalid");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), null, observation(),
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.observationAndImageTogether");
    }

    @Test
    void aggregate_imageWithoutObservation_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_imageWithoutObservation_isInvalid");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), image(), null,
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.observationAndImageTogether");
    }

    @Test
    void mismatchedImageParentReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("mismatchedImageParentReportsViolation");
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> wrongParent = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                InsectSpeciesName.of("wrong-species"),
                Instant.now(),
                FileName.of("IMG_0001.jpg"),
                OBSERVATION_ID);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), wrongParent, observation(),
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.imageParentMatchesIdentifiedRank");
    }

    @Test
    void mismatchedObservationSubjectReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("mismatchedObservationSubjectReportsViolation");
        OrganismObservation<InsectObservationId, InsectRankName> wrongSubject = new OrganismObservation<InsectObservationId, InsectRankName>(
                OBSERVATION_ID,
                NaturalistName.of("pat"),
                InsectSpeciesName.of("wrong-species"),
                Instant.now(),
                null, null, null, null);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), image(), wrongSubject,
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.observationSubjectMatchesIdentifiedRank");
    }

    @Test
    void mismatchedImageObservationIdReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("mismatchedImageObservationIdReportsViolation");
        InsectObservationId differentObservationId = InsectObservationId.create();
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> imageWithWrongObsId = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                SPECIES_NAME,
                Instant.now(),
                FileName.of("IMG_0001.jpg"),
                differentObservationId);
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), imageWithWrongObsId, observation(),
                List.of(), List.of(), Map.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.imageObservationIdMatchesObservation");
    }

    // ----- fixtures -----

    private static final InsectSpeciesName SPECIES_NAME = InsectSpeciesName.of("vanessa-cardui");
    private static final InsectGenusName GENUS_NAME = InsectGenusName.of("vanessa");
    private static final InsectObservationId OBSERVATION_ID = InsectObservationId.create();

    private static CatalogIdentification validCatalogIdentification() {
        return new CatalogIdentification(
                new IdentifiedRankEntity.Species(species()), taxonomy(), image(), observation(),
                List.of(), List.of(), Map.of());
    }

    private static InsectSpeciesInfo species() {
        return new InsectSpeciesInfo(
                SPECIES_NAME, GENUS_NAME,
                TaxonomicSpecies.of("cardui"),
                description(),
                Set.of(CommonName.of("Painted Lady")),
                null, null, null, null, null, null, null, null, null);
    }

    private static TaxonomicClassification taxonomy() {
        return new TaxonomicClassification(
                TaxonomicOrder.of("Lepidoptera"),
                TaxonomicFamily.of("Nymphalidae"),
                TaxonomicGenus.of("Vanessa"),
                TaxonomicSpecies.of("cardui"));
    }

    private static OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image() {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                SPECIES_NAME,
                Instant.now(),
                FileName.of("IMG_0001.jpg"),
                OBSERVATION_ID);
    }

    private static OrganismObservation<InsectObservationId, InsectRankName> observation() {
        return new OrganismObservation<InsectObservationId, InsectRankName>(
                OBSERVATION_ID,
                NaturalistName.of("pat"),
                SPECIES_NAME,
                Instant.now(),
                null, null, null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
