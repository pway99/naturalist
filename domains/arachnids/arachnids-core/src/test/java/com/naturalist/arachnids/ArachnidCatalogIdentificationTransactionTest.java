package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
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

class ArachnidCatalogIdentificationTransactionTest {

    private static final Observer observer = Observer.forClass(ArachnidCatalogIdentificationTransactionTest.class);

    private static final ArachnidOrderName ARANEAE = TestArachnidsIdentifiers.ArachnidOrders.Araneae.name;
    private static final ArachnidGenusName MISUMESSUS = TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery query;
    @Wired
    ArachnidCatalogIdentificationTransaction transaction;

    @Test
    void execute_newFamilyGenusSpecies_insertedTopDown() {
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), ARANEAE,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null);
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"), family.name(), family.family(),
                TaxonomicGenus.of("Testgenus"), description(), Set.of());
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("testgenus-vatia"), genus.name(),
                TaxonomicSpecies.of("vatia"), description(), Set.of(), null, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(species.name());
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image =
                image(species.name(), observation.id());

        transaction.execute(new ArachnidCatalogIdentification(
                null, family, genus, species, species.name(), observation, image));

        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.genera().getByName(genus.name())).contains(genus);
        assertThat(query.species().getByName(species.name())).contains(species);
        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void execute_existingGenus_onlySpeciesInserted() {
        Optional<ArachnidGenus> genusBefore = query.genera().getByName(MISUMESSUS);
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(species.name());
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image =
                image(species.name(), observation.id());

        transaction.execute(new ArachnidCatalogIdentification(
                null, null, null, species, species.name(), observation, image));

        assertThat(genusBefore).isPresent();
        assertThat(query.genera().getByName(MISUMESSUS)).isEqualTo(genusBefore);
        assertThat(query.species().getByName(species.name())).contains(species);
        assertThat(query.observations().getByName(observation.id())).contains(observation);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void aggregate_imageWithoutObservation_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_imageWithoutObservation_isInvalid");
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, null, MISUMESSUS, null, image(MISUMESSUS, ArachnidObservationId.create()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".identification.observationAndImageTogether");
    }

    @Test
    void aggregate_observationWithoutImage_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_observationWithoutImage_isInvalid");
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, null, MISUMESSUS, observation(MISUMESSUS), null);

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".identification.observationAndImageTogether");
    }

    @Test
    void aggregate_imageForOtherObservation_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_imageForOtherObservation_isInvalid");
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(MISUMESSUS);
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image =
                image(MISUMESSUS, ArachnidObservationId.create());
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, null, MISUMESSUS, observation, image);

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
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), ARANEAE,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null);
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of());
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(genus.name());
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, family, genus, null, genus.name(), observation, image(genus.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newGenusUnderNewFamily");
    }

    @Test
    void aggregate_identifiedAboveDeepestNewRank_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_identifiedAboveDeepestNewRank_isInvalid");
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(MISUMESSUS);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, species, MISUMESSUS, observation, image(MISUMESSUS, observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.identifiedIsDeepestNewRank");
    }

    @Test
    void execute_newOrderFamily_insertedTopDown() {
        ArachnidOrder order = testOrder();
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), order.name(),
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(family.name());
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image =
                image(family.name(), observation.id());

        transaction.execute(new ArachnidCatalogIdentification(
                order, family, null, null, family.name(), observation, image));

        assertThat(query.orders().getByName(order.name())).contains(order);
        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.images().getByName(image.id())).contains(image);
    }

    @Test
    void aggregate_newOrderAboveCataloguedFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newOrderAboveCataloguedFamily_isInvalid");
        ArachnidOrder order = testOrder();
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of());
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(genus.name());
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                order, null, genus, null, genus.name(), observation, image(genus.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newRanksUnbroken");
    }

    @Test
    void aggregate_newSpeciesUnderOtherNewGenus_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newSpeciesUnderOtherNewGenus_isInvalid");
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of());
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(species.name());
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, genus, species, species.name(), observation, image(species.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newSpeciesUnderNewGenus");
    }

    @Test
    void aggregate_newFamilyUnderOtherNewOrder_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newFamilyUnderOtherNewOrder_isInvalid");
        ArachnidOrder order = testOrder();
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), ARANEAE,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = observation(family.name());
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                order, family, null, null, family.name(), observation, image(family.name(), observation.id()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newFamilyUnderNewOrder");
    }

    private static OrganismObservation<ArachnidObservationId, ArachnidRankName> observation(ArachnidRankName subject) {
        return new OrganismObservation<ArachnidObservationId, ArachnidRankName>(ArachnidObservationId.create(),
                NaturalistName.of("patrick-way"), subject, Instant.parse("2026-07-20T09:00:00Z"), "on the zinnia",
                null, null, null);
    }

    private static OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image(
            ArachnidRankName parent, ArachnidObservationId observationId) {
        return new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(ArachnidImageId.create(),
                parent, Instant.parse("2026-07-20T09:00:00Z"), FileName.of("zinnia-crab-spider.jpg"), observationId);
    }

    private static ArachnidOrder testOrder() {
        return new ArachnidOrder(ArachnidOrderName.of("testorderales"), TaxonomicOrder.of("Testorderales"),
                description(), Set.of(), CladeName.of("arachnida"));
    }

    private static Description description() {
        return new Description("A crab spider.", "A small crab spider.", "A small ambush spider.",
                "A small ambush spider waiting on a flower.");
    }
}
