package com.naturalist.plants;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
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

        transaction.execute(new PlantCatalogIdentification(
                null, null, genus, species, species.name(), Set.of()));

        assertThat(query.genera().getByName(genus.name())).contains(genus);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void execute_existingGenus_onlySpeciesInserted() {
        Optional<PlantGenus> genusBefore = query.genera().getByName(THYMUS);
        PlantSpecies species = testSpecies(THYMUS);

        transaction.execute(new PlantCatalogIdentification(
                null, null, null, species, species.name(), Set.of()));

        assertThat(genusBefore).isPresent();
        assertThat(query.genera().getByName(THYMUS)).isEqualTo(genusBefore);
        assertThat(query.species().getByName(species.name())).contains(species);
    }

    @Test
    void execute_newOrderFamily_insertedTopDown() {
        PlantOrder order = testOrder();
        PlantFamily family = testFamily(order.name());

        transaction.execute(new PlantCatalogIdentification(
                order, family, null, null, family.name(), Set.of()));

        assertThat(query.orders().getByName(order.name())).contains(order);
        assertThat(query.families().getByName(family.name())).contains(family);
    }

    @Test
    void aggregate_newGenusUnderOtherNewFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newGenusUnderOtherNewFamily_isInvalid");
        PlantFamily family = testFamily(PlantOrderName.of("lamiales"));
        PlantGenus genus = testGenus(LAMIACEAE);
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, family, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newGenusUnderNewFamily");
    }

    @Test
    void aggregate_newOrderAboveCataloguedFamily_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_newOrderAboveCataloguedFamily_isInvalid");
        PlantGenus genus = testGenus(LAMIACEAE);
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                testOrder(), null, genus, null, genus.name(), Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.newRanksUnbroken");
    }

    @Test
    void aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aSpeciesNotIdentifiedToDescribe_isInvalid");
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, null, THYMUS, Set.of(PlantSpeciesName.of("thymus-vulgaris")));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.rankDescribable");
    }

    @Test
    void aggregate_aNewRankWithRealTextToDescribe_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_aNewRankWithRealTextToDescribe_isInvalid");
        PlantSpecies species = testSpecies(THYMUS);
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, species, species.name(), Set.of(species.name()));

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.queuedNewRanksHoldPlaceholder");
    }

    @Test
    void aggregate_identifiedAboveDeepestNewRank_isInvalid() {
        MethodObserver methodObserver = observer.forMethod("aggregate_identifiedAboveDeepestNewRank_isInvalid");
        PlantSpecies species = testSpecies(THYMUS);
        PlantCatalogIdentification identification = new PlantCatalogIdentification(
                null, null, null, species, THYMUS, Set.of());

        InvariantObservation result = methodObserver.observable(identification, "identification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".identification.identifiedIsDeepestNewRank");
    }

    private static PlantOrder testOrder() {
        return new PlantOrder(PlantOrderName.of("testorderales"), TaxonomicOrder.of("Testorderales"),
                description(), Set.of(), CladeName.of("archaeplastida"), null);
    }

    private static PlantFamily testFamily(PlantOrderName orderName) {
        return new PlantFamily(PlantFamilyName.of("testtransactionaceae"), orderName,
                TaxonomicFamily.of("Testtransactionaceae"), description(), Set.of(), null);
    }

    private static PlantGenus testGenus(PlantFamilyName familyName) {
        return new PlantGenus(PlantGenusName.of("testgenus"), familyName, TaxonomicFamily.of("Lamiaceae"),
                TaxonomicGenus.of("Testgenus"), description(), Set.of(), null);
    }

    private static PlantSpecies testSpecies(PlantGenusName genusName) {
        return new PlantSpecies(PlantSpeciesName.of(NamedValues.value(genusName) + "-testensis"), genusName,
                TaxonomicSpecies.of("testensis"), description(), GrowthHabit.SUBSHRUB, LifeCycle.PERENNIAL,
                Set.of(), Set.of(), null);
    }

    private static Description description() {
        return new Description("A thyme.", "A small thyme.", "A low woody thyme.", "A low woody thyme in the gravel.");
    }
}
