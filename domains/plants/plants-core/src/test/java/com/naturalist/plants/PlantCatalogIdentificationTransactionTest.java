package com.naturalist.plants;

import com.naturalist.clades.CladeName;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlantCatalogIdentificationTransactionTest {

    private static final Observer observer = Observer.forClass(PlantCatalogIdentificationTransactionTest.class);

    private static final PlantFamilyName LAMIACEAE = PlantFamilyName.of("lamiaceae");
    private static final PlantGenusName THYMUS = PlantGenusName.of("thymus");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantQuery query;
    @Wired
    PlantCatalogIdentificationTransaction transaction;

    @Test
    void execute_newGenusAndSpecies_insertedTopDown() {
        PlantGenus genus = testGenus(LAMIACEAE);
        PlantSpecies species = testSpecies(genus.name());
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(species.name());
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = image(species.name(), observation.id());

        transaction.execute(new PlantCatalogIdentification(
                null, null, genus, species, species.name(), observation, image));

        assertThat(query.genera().getByName(genus.name())).contains(genus);
        assertThat(query.species().getByName(species.name())).contains(species);
        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void execute_existingGenus_onlySpeciesInserted() {
        Optional<PlantGenus> genusBefore = query.genera().getByName(THYMUS);
        PlantSpecies species = testSpecies(THYMUS);
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(species.name());
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = image(species.name(), observation.id());

        transaction.execute(new PlantCatalogIdentification(
                null, null, null, species, species.name(), observation, image));

        assertThat(genusBefore).isPresent();
        assertThat(query.genera().getByName(THYMUS)).isEqualTo(genusBefore);
        assertThat(query.species().getByName(species.name())).contains(species);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void execute_newOrderFamily_insertedTopDown() {
        PlantOrder order = testOrder();
        PlantFamily family = testFamily(order.name());
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(family.name());
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = image(family.name(), observation.id());

        transaction.execute(new PlantCatalogIdentification(
                order, family, null, null, family.name(), observation, image));

        assertThat(query.orders().getByName(order.name())).contains(order);
        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void aggregate_imageWithoutObservation_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_imageWithoutObservation_isInvalid");
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, null, THYMUS, null, image(THYMUS, PlantObservationId.create()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".identification.observationAndImageTogether");
    }

    @Test
    void aggregate_observationWithoutImage_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_observationWithoutImage_isInvalid");
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, null, THYMUS, observation(THYMUS), null);

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".identification.observationAndImageTogether");
    }

    @Test
    void aggregate_imageForOtherObservation_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_imageForOtherObservation_isInvalid");
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(THYMUS);
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image =
                image(THYMUS, PlantObservationId.create());
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, null, THYMUS, observation, image);

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.imageObservationIdMatchesObservation");
        assertThatThrownBy(() -> transaction.execute(identification))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(query.observations().getByName(observation.id())).isEmpty();
    }

    @Test
    void aggregate_newGenusUnderOtherNewFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newGenusUnderOtherNewFamily_isInvalid");
        PlantFamily family = testFamily(PlantOrderName.of("lamiales"));
        PlantGenus genus = testGenus(LAMIACEAE);
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(genus.name());
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, family, genus, null, genus.name(), observation, image(genus.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newGenusUnderNewFamily");
    }

    @Test
    void aggregate_newOrderAboveCataloguedFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newOrderAboveCataloguedFamily_isInvalid");
        PlantGenus genus = testGenus(LAMIACEAE);
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(genus.name());
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                testOrder(), null, genus, null, genus.name(), observation, image(genus.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newRanksUnbroken");
    }

    @Test
    void aggregate_identifiedAboveDeepestNewRank_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_identifiedAboveDeepestNewRank_isInvalid");
        PlantSpecies species = testSpecies(THYMUS);
        OrganismObservation<PlantObservationId, PlantRankName> observation = observation(THYMUS);
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, species, THYMUS, observation, image(THYMUS, observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.identifiedIsDeepestNewRank");
    }

    private static PlantOrder testOrder() {
        return new PlantOrder(PlantOrderName.of("testorderales"), TaxonomicOrder.of("Testorderales"),
                description(), Set.of(), CladeName.of("archaeplastida"));
    }

    private static PlantFamily testFamily(PlantOrderName orderName) {
        return new PlantFamily(PlantFamilyName.of("testtransactionaceae"), orderName,
                TaxonomicFamily.of("Testtransactionaceae"), description(), Set.of());
    }

    private static PlantGenus testGenus(PlantFamilyName familyName) {
        return new PlantGenus(PlantGenusName.of("testgenus"), familyName, TaxonomicFamily.of("Lamiaceae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of());
    }

    private static PlantSpecies testSpecies(PlantGenusName genusName) {
        return new PlantSpecies(PlantSpeciesName.of(NamedValues.value(genusName) + "-testensis"), genusName,
                TaxonomicSpecies.of("testensis"), description(), GrowthHabit.SUBSHRUB, LifeCycle.PERENNIAL,
                Set.of(), Set.of());
    }

    private static OrganismObservation<PlantObservationId, PlantRankName> observation(PlantRankName subject) {
        return new OrganismObservation<PlantObservationId, PlantRankName>(PlantObservationId.create(),
                NaturalistName.of("patrick-way"), subject, Instant.parse("2026-07-20T09:00:00Z"), "in the gravel bed",
                null, null, null);
    }

    private static OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image(
            PlantRankName parent, PlantObservationId observationId) {
        return new OrganismImage<PlantImageId, PlantObservationId, PlantRankName>(PlantImageId.create(),
                parent, Instant.parse("2026-07-20T09:00:00Z"), FileName.of("gravel-thyme.jpg"), observationId);
    }

    private static Description description() {
        return new Description("A thyme.", "A small thyme.", "A low woody thyme.", "A low woody thyme in the gravel.");
    }
}
