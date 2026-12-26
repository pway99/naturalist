package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankCitation;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicClassification;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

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
    void nullIdentifiedRankReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullIdentifiedRankReportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                null, taxonomy(), List.of(), List.of(), Set.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.identifiedRank");
    }

    @Test
    void anIdentifiedRankWithoutItsEntityReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("anIdentifiedRankWithoutItsEntityReportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(null), taxonomy(), List.of(), List.of(), Set.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.identifiedRank.species");
    }

    @Test
    void nullTaxonomyReportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullTaxonomyReportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(species()), null,
                List.of(), List.of(), Set.of());

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".catalogIdentification.taxonomy");
    }

    @Test
    void theIdentifiedSpeciesHoldingThePlaceholder_mayBeDescribed() {
        MethodObserver methodObserver = observer.forMethod("theIdentifiedSpeciesHoldingThePlaceholder_mayBeDescribed");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(species().withDescription(Description.PLACEHOLDER)), taxonomy(),
                List.of(), List.of(), Set.of(SPECIES_NAME));

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void anotherSpeciesToDescribe_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("anotherSpeciesToDescribe_reportsViolation");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(species()), taxonomy(),
                List.of(), List.of(), Set.of(InsectSpeciesName.of("vanessa-atalanta")));

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.rankDescribable");
    }

    @Test
    void anIdentifiedRankWithRealText_isNotDescribedAgain() {
        MethodObserver methodObserver = observer.forMethod("anIdentifiedRankWithRealText_isNotDescribedAgain");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(species()), taxonomy(),
                List.of(), List.of(), Set.of(SPECIES_NAME));

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.queuedIdentifiedRankHoldsPlaceholder");
    }

    @Test
    void anInvalidCitation_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("anInvalidCitation_reportsViolation");
        RankCitation unsourced = new RankCitation(new EntityRef(new InsectsDomain(), SPECIES_NAME), null, "a note");
        CatalogIdentification id = new CatalogIdentification(
                new IdentifiedRank.Species(species()), taxonomy(),
                List.of(), List.of(), Set.of(), List.of(unsourced));

        InvariantObservation result = methodObserver.observable(id, "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .isNotEmpty()
                .allSatisfy(name -> assertThat(name).startsWith(".catalogIdentification.citations"));
    }

    // ----- fixtures -----

    private static final InsectSpeciesName SPECIES_NAME = InsectSpeciesName.of("vanessa-cardui");
    private static final InsectGenusName GENUS_NAME = InsectGenusName.of("vanessa");

    private static CatalogIdentification validCatalogIdentification() {
        return new CatalogIdentification(
                new IdentifiedRank.Species(species()), taxonomy(),
                List.of(), List.of(), Set.of());
    }

    private static InsectSpeciesInfo species() {
        return new InsectSpeciesInfo(
                SPECIES_NAME, GENUS_NAME,
                TaxonomicSpecies.of("cardui"),
                description(),
                Set.of(CommonName.of("Painted Lady")),
                null, null, null, null, null, null, null, null, null, null);
    }

    private static TaxonomicClassification taxonomy() {
        return new TaxonomicClassification(
                TaxonomicOrder.of("Lepidoptera"),
                TaxonomicFamily.of("Nymphalidae"),
                TaxonomicGenus.of("Vanessa"),
                TaxonomicSpecies.of("cardui"));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void aParentPageUnderAMalformedName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("aParentPageUnderAMalformedName_reportsViolation");

        InvariantObservation result = methodObserver.observable(
                withParentPages(Map.of(InsectFamilyName.of("Not A Slug"), EolPageId.of("4276"))), "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.parentPages.rank");
    }

    @Test
    void anInvalidParentPage_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("anInvalidParentPage_reportsViolation");

        InvariantObservation result = methodObserver.observable(
                withParentPages(Map.of(GENUS_NAME, EolPageId.of(""))), "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.parentPages.page");
    }

    @Test
    void aHeldRankTheTaxonomyDoesNotName_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("aHeldRankTheTaxonomyDoesNotName_reportsViolation");
        InsectOrderInfo diptera = new InsectOrderInfo(InsectOrderName.of("diptera"), TaxonomicOrder.of("Diptera"),
                description(), Set.of(), null, null);

        InvariantObservation result = methodObserver.observable(
                holding(new HeldRanks(diptera, null, null, null)), "catalogIdentification");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".catalogIdentification.heldRanksAreOfThisTaxonomy");
    }

    /** A new rank is judged whole, the placement it takes included, so a stored rank's other rules refuse nothing. */
    @Test
    void aHeldRankThatBreaksAnotherRule_isStillTheParent() {
        MethodObserver methodObserver = observer.forMethod("aHeldRankThatBreaksAnotherRule_isStillTheParent");
        InsectOrderInfo broken = new InsectOrderInfo(InsectOrderName.of("lepidoptera"),
                TaxonomicOrder.of("Lepidoptera"), null, Set.of(), CladeName.of("Not A Slug"), null);

        InvariantObservation result = methodObserver.observable(
                holding(new HeldRanks(broken, null, null, null)), "catalogIdentification");

        assertThat(result.violations()).isEmpty();
    }

    private static CatalogIdentification holding(HeldRanks held) {
        return new CatalogIdentification(new IdentifiedRank.Species(species()), taxonomy(), List.of(), List.of(),
                Set.of(), List.of(), Map.of(), held);
    }

    private static CatalogIdentification withParentPages(Map<InsectRankName, EolPageId> parentPages) {
        return new CatalogIdentification(new IdentifiedRank.Species(species()), taxonomy(), List.of(), List.of(),
                Set.of(), List.of(), parentPages, HeldRanks.NONE);
    }
}
