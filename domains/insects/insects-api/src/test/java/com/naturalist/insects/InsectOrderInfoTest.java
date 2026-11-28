package com.naturalist.insects;

import com.naturalist.fieldnotes.CommonName;
import com.naturalist.RandomValue;
import com.naturalist.clades.Clade;
import com.naturalist.clades.Holometabola;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.observability.Observable;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectOrderInfoTest {
    private static final Observer observer = Observer.forClass(InsectOrderInfoTest.class);

    @Test
    void validOrderPassesAllInvariants() {
        MethodObserver mo = observer.forMethod("validOrderPassesAllInvariants");
        InsectOrderInfo order = new InsectOrderInfo(
                InsectOrderName.of("diptera"),
                TaxonomicOrder.of("Diptera"),
                description(),
                Set.of(),
                null);

        InvariantObservation result = mo.namedEntity(order, "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullComponentsProduceExpectedInvariantViolations() {
        MethodObserver mo = observer.forMethod("nullComponentsProduceExpectedInvariantViolations");
        InsectOrderInfo order = new InsectOrderInfo(
                null, null, null, null, null);

        InvariantObservation result = mo.namedEntity(order, "order");

        assertThat(result.violationNamesRemovingPrefix(mo.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".order.name",
                        ".order.order",
                        ".order.description",
                        ".order.commonNames");
    }

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedClade() {
        InsectOrderInfo order = orderWithPlacedIn(null);

        InsectOrderInfo updated = order.withPlacedIn(new Holometabola());

        assertThat(updated.placedIn()).isEqualTo(new Holometabola());
        assertThat(order.placedIn()).isNull();
    }

    private static InsectOrderInfo orderWithPlacedIn(Clade placedIn) {
        return new InsectOrderInfo(
                InsectOrderName.of("diptera"),
                TaxonomicOrder.of("Diptera"),
                description(),
                Set.of(),
                placedIn);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void displayName_prefersAlphabeticallyFirstCommonName() {
        InsectOrderInfo rank = orderWith(Set.of(CommonName.of("Zebra Swallowtail"), CommonName.of("Pipevine Swallowtail")));

        assertThat(rank.displayName()).isEqualTo("Pipevine Swallowtail");
    }

    @Test
    void displayName_fallsBackToScientificName() {
        InsectOrderInfo rank = orderWith(Set.of());

        assertThat(rank.displayName()).isEqualTo("Lepidoptera");
    }

    private static Description displayNameDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    private static InsectOrderInfo orderWith(Set<CommonName> commonNames) {
        return new InsectOrderInfo(InsectOrderName.of("lepidoptera"), TaxonomicOrder.of("Lepidoptera"),
                displayNameDescription(), commonNames, null);
    }

    // ----- nameIsSlugOfOrder -----

    @Test
    void nameIsSlugOfOrder_holdsWhenTheNameIsTheScientificNameSlugged() {
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), TaxonomicOrder.of("Lepidoptera"), ruleDescription(), Set.of(), null))).isEmpty();
    }

    @Test
    void nameIsSlugOfOrder_isViolatedWhenTheNameSpellsAnotherTaxon() {
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), TaxonomicOrder.of("Diptera"), ruleDescription(), Set.of(), null))).containsExactly(".entity.nameIsSlugOfOrder");
    }

    @Test
    void nameIsSlugOfOrder_isNotReportedWhenAPartIsMissing() {
        assertThat(violationsOf(new InsectOrderInfo(null, TaxonomicOrder.of("Lepidoptera"), ruleDescription(), Set.of(), null))).containsExactly(".entity.name");
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), null, ruleDescription(), Set.of(), null))).containsExactly(".entity.order");
    }

    private static Description ruleDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    /** The names of every violation the Observer finds walking {@code entity}, without the observation prefix. */
    private static Set<String> violationsOf(Observable entity) {
        MethodObserver mo = Observer.forClass(InsectOrderInfoTest.class).forMethod("violationsOf");
        return mo.observable(entity, "entity").violationNamesRemovingPrefix(mo.observationPoint());
    }
}
