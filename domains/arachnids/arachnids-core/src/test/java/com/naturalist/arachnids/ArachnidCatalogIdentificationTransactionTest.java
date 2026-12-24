package com.naturalist.arachnids;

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
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null, null);
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"), family.name(), family.family(),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("testgenus-vatia"), genus.name(),
                TaxonomicSpecies.of("vatia"), description(), Set.of(), null, null, null);

        transaction.execute(new ArachnidCatalogIdentification(
                null, family, genus, species, species.name(), Set.of()));

        assertThat(query.families().getByName(family.name())).contains(family);
        assertThat(query.genera().getByName(genus.name())).contains(genus);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void execute_existingGenus_onlySpeciesInserted() {
        Optional<ArachnidGenus> genusBefore = query.genera().getByName(MISUMESSUS);
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null, null);

        transaction.execute(new ArachnidCatalogIdentification(
                null, null, null, species, species.name(), Set.of()));

        assertThat(genusBefore).isPresent();
        assertThat(query.genera().getByName(MISUMESSUS)).isEqualTo(genusBefore);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void aggregate_newGenusUnderOtherNewFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newGenusUnderOtherNewFamily_isInvalid");
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), ARANEAE,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null, null);
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, family, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newGenusUnderNewFamily");
    }

    @Test
    void aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid");
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, null, MISUMESSUS, Set.of(ArachnidSpeciesName.of("misumessus-testensis")));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.rankDescribable");
    }

    @Test
    void aggregate_aNewRankWithRealTextToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aNewRankWithRealTextToDescribe_isInvalid");
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null, null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, species, species.name(), Set.of(species.name()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.queuedNewRanksHoldPlaceholder");
    }

    @Test
    void aggregate_identifiedAboveDeepestNewRank_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_identifiedAboveDeepestNewRank_isInvalid");
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null, null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, species, MISUMESSUS, Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.identifiedIsDeepestNewRank");
    }

    @Test
    void aggregate_nullCitations_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_nullCitations_isInvalid");
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, null, null, MISUMESSUS, Set.of(), null);

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.citations");
    }

    @Test
    void execute_newOrderFamily_insertedTopDown() {
        ArachnidOrder order = testOrder();
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), order.name(),
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null, null);

        transaction.execute(new ArachnidCatalogIdentification(
                order, family, null, null, family.name(), Set.of()));

        assertThat(query.orders().getByName(order.name())).contains(order);
        assertThat(query.families().getByName(family.name())).contains(family);
    }

    @Test
    void aggregate_newOrderAboveCataloguedFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newOrderAboveCataloguedFamily_isInvalid");
        ArachnidOrder order = testOrder();
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                order, null, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newRanksUnbroken");
    }

    @Test
    void aggregate_newSpeciesUnderOtherNewGenus_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newSpeciesUnderOtherNewGenus_isInvalid");
        ArachnidGenus genus = new ArachnidGenus(ArachnidGenusName.of("testgenus"),
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name, TaxonomicFamily.of("Thomisidae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
        ArachnidSpecies species = new ArachnidSpecies(ArachnidSpeciesName.of("misumessus-testensis"), MISUMESSUS,
                TaxonomicSpecies.of("testensis"), description(), Set.of(), null, null, null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                null, null, genus, species, species.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newSpeciesUnderNewGenus");
    }

    @Test
    void aggregate_newFamilyUnderOtherNewOrder_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newFamilyUnderOtherNewOrder_isInvalid");
        ArachnidOrder order = testOrder();
        ArachnidFamily family = new ArachnidFamily(ArachnidFamilyName.of("test-transaction-idae"), ARANEAE,
                TaxonomicFamily.of("Testtransactionidae"), description(), Set.of(), HuntingStrategy.AMBUSH, null, null);
        ArachnidCatalogIdentification identification = new ArachnidCatalogIdentification(
                order, family, null, null, family.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newFamilyUnderNewOrder");
    }

    private static ArachnidOrder testOrder() {
        return new ArachnidOrder(ArachnidOrderName.of("testorderales"), TaxonomicOrder.of("Testorderales"),
                description(), Set.of(), CladeName.of("arachnida"), null);
    }

    private static Description description() {
        return new Description("A crab spider.", "A small crab spider.", "A small ambush spider.",
                "A small ambush spider waiting on a flower.");
    }
}
