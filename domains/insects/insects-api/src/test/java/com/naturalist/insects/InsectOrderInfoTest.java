package com.naturalist.insects;

import com.naturalist.fieldnotes.CommonName;
import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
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
        MethodObserver methodObserver = observer.forMethod("validOrderPassesAllInvariants");
        InsectOrderInfo order = new InsectOrderInfo(
                InsectOrderName.of("diptera"),
                TaxonomicOrder.of("Diptera"),
                description(),
                Set.of(),
                null, null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullComponentsProduceExpectedInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponentsProduceExpectedInvariantViolations");
        InsectOrderInfo order = new InsectOrderInfo(
                null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".order.name",
                        ".order.order",
                        ".order.description",
                        ".order.commonNames");
    }

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedCladeName() {
        InsectOrderInfo order = orderWithPlacedIn(null);

        InsectOrderInfo updated = order.withPlacedIn(CladeName.of("holometabola"));

        assertThat(updated.placedIn()).isEqualTo(CladeName.of("holometabola"));
        assertThat(order.placedIn()).isNull();
    }

    private static InsectOrderInfo orderWithPlacedIn(CladeName placedIn) {
        return new InsectOrderInfo(
                InsectOrderName.of("diptera"),
                TaxonomicOrder.of("Diptera"),
                description(),
                Set.of(),
                placedIn, null);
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
                displayNameDescription(), commonNames, null, null);
    }

    // ----- nameIsSlugOfOrder -----

    @Test
    void nameIsSlugOfOrder_holdsWhenTheNameIsTheScientificNameSlugged() {
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), TaxonomicOrder.of("Lepidoptera"), ruleDescription(), Set.of(), null, null))).isEmpty();
    }

    @Test
    void nameIsSlugOfOrder_isViolatedWhenTheNameSpellsAnotherTaxon() {
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), TaxonomicOrder.of("Diptera"), ruleDescription(), Set.of(), null, null))).containsExactly(".entity.nameIsSlugOfOrder");
    }

    @Test
    void nameIsSlugOfOrder_isNotReportedWhenAPartIsMissing() {
        assertThat(violationsOf(new InsectOrderInfo(null, TaxonomicOrder.of("Lepidoptera"), ruleDescription(), Set.of(), null, null))).containsExactly(".entity.name");
        assertThat(violationsOf(new InsectOrderInfo(InsectOrderName.of("lepidoptera"), null, ruleDescription(), Set.of(), null, null))).containsExactly(".entity.order");
    }

    private static Description ruleDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    /** The names of every violation the Observer finds walking {@code entity}, without the observation prefix. */
    private static Set<String> violationsOf(Observable entity) {
        MethodObserver methodObserver = Observer.forClass(InsectOrderInfoTest.class).forMethod("violationsOf");
        return methodObserver.observable(entity, "entity").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void placedIn_isViolatedWhenNotACladeSlug() {
        assertThat(violationsOf(orderWithPlacedIn(null).withPlacedIn(CladeName.of("Not A Slug")))).containsExactly(".entity.placedIn");
    }

    @Test
    void placedIn_holdsWhenNull() {
        assertThat(violationsOf(orderWithPlacedIn(null))).doesNotContain(".entity.placedIn");
    }
}
