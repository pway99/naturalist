package com.naturalist.vertebrates;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateCatalogIdentificationTransactionTest {

    private static final Observer observer = Observer.forClass(VertebrateCatalogIdentificationTransactionTest.class);

    private static final VertebrateOrderName SQUAMATA = TestVertebratesIdentifiers.VertebrateOrders.Squamata.name;
    private static final VertebrateGenusName CROTALUS = TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateQuery query;
    @Wired
    VertebrateCatalogIdentificationTransaction transaction;

    @Test
    void execute_newFamilyGenusSpecies_insertedTopDown() {
        VertebrateFamily family = new VertebrateFamily(VertebrateFamilyName.of("test-transaction-idae"), SQUAMATA,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), null, null);
        VertebrateGenus genus = new VertebrateGenus(VertebrateGenusName.of("testgenus"), family.name(), family.family(),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        VertebrateSpecies species = new VertebrateSpecies(VertebrateSpeciesName.of("testgenus-vatia"), genus.name(),
                TaxonomicSpecies.of("vatia"), description(), Set.of(), null);

        transaction.execute(new VertebrateCatalogIdentification(
                null, family, genus, species, species.name(), Set.of()));

        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.genera().getByName(genus.name())).contains(genus);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void execute_existingGenus_onlySpeciesInserted() {
        Optional<VertebrateGenus> genusBefore = query.genera().getByName(CROTALUS);
        VertebrateSpecies species = new VertebrateSpecies(VertebrateSpeciesName.of("crotalus-testensis"), CROTALUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null);

        transaction.execute(new VertebrateCatalogIdentification(
                null, null, null, species, species.name(), Set.of()));

        assertThat(genusBefore).isPresent();
        assertThat(query.genera().getByName(CROTALUS)).isEqualTo(genusBefore);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void aggregate_newGenusUnderOtherNewFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newGenusUnderOtherNewFamily_isInvalid");
        VertebrateFamily family = new VertebrateFamily(VertebrateFamilyName.of("test-transaction-idae"), SQUAMATA,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), null, null);
        VertebrateGenus genus = new VertebrateGenus(VertebrateGenusName.of("testgenus"),
                TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name, TaxonomicFamily.of("Viperidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, family, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newGenusUnderNewFamily");
    }

    @Test
    void aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid");
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, null, null, null, CROTALUS, Set.of(VertebrateSpeciesName.of("crotalus-testensis")));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.rankDescribable");
    }

    @Test
    void aggregate_aNewRankWithRealTextToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aNewRankWithRealTextToDescribe_isInvalid");
        VertebrateSpecies species = new VertebrateSpecies(VertebrateSpeciesName.of("crotalus-testensis"), CROTALUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, null, null, species, species.name(), Set.of(species.name()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.queuedNewRanksHoldPlaceholder");
    }

    @Test
    void aggregate_identifiedAboveDeepestNewRank_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_identifiedAboveDeepestNewRank_isInvalid");
        VertebrateSpecies species = new VertebrateSpecies(VertebrateSpeciesName.of("crotalus-testensis"), CROTALUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, null, null, species, CROTALUS, Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.identifiedIsDeepestNewRank");
    }

    @Test
    void aggregate_nullCitations_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_nullCitations_isInvalid");
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, null, null, null, CROTALUS, Set.of(), null);

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.citations");
    }

    @Test
    void execute_newOrderFamily_insertedTopDown() {
        VertebrateOrder order = testOrder();
        VertebrateFamily family = new VertebrateFamily(VertebrateFamilyName.of("test-transaction-idae"), order.name(),
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), null, null);

        transaction.execute(new VertebrateCatalogIdentification(
                order, family, null, null, family.name(), Set.of()));

        assertThat(query.orders().getByName(order.name())).contains(order);
        assertThat(query.families().getByName(family.name())).contains(family);
    }

    @Test
    void aggregate_newOrderAboveCataloguedFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newOrderAboveCataloguedFamily_isInvalid");
        VertebrateOrder order = testOrder();
        VertebrateGenus genus = new VertebrateGenus(VertebrateGenusName.of("testgenus"),
                TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name, TaxonomicFamily.of("Viperidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                order, null, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newRanksUnbroken");
    }

    @Test
    void aggregate_newSpeciesUnderOtherNewGenus_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newSpeciesUnderOtherNewGenus_isInvalid");
        VertebrateGenus genus = new VertebrateGenus(VertebrateGenusName.of("testgenus"),
                TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name, TaxonomicFamily.of("Viperidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        VertebrateSpecies species = new VertebrateSpecies(VertebrateSpeciesName.of("crotalus-testensis"), CROTALUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                null, null, genus, species, species.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newSpeciesUnderNewGenus");
    }

    @Test
    void aggregate_newFamilyUnderOtherNewOrder_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newFamilyUnderOtherNewOrder_isInvalid");
        VertebrateOrder order = testOrder();
        VertebrateFamily family = new VertebrateFamily(VertebrateFamilyName.of("test-transaction-idae"), SQUAMATA,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), null, null);
        VertebrateCatalogIdentification identification = new VertebrateCatalogIdentification(
                order, family, null, null, family.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newFamilyUnderNewOrder");
    }

    private static VertebrateOrder testOrder() {
        return new VertebrateOrder(VertebrateOrderName.of("testorderales"), VertebrateGroup.REPTILE, TaxonomicOrder.of("Testorderales"),
                description(), Set.of(), CladeName.of("reptilia"), null);
    }

    private static Description description() {
        return new Description("A test lizard.", "A small test lizard.", "A test lizard of dry places.",
                "A test lizard, found nowhere.");
    }
}
