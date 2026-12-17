package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantOrderTest {

    private static final Observer observer = Observer.forClass(PlantOrderTest.class);

    @Test
    void fullyPopulatedOrderIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedOrderIsValid");
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("lamiales"),
                TaxonomicOrder.of("Lamiales"),
                description(),
                Set.of(CommonName.of("mint order")),
                CladeName.of("magnoliids"), null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void emptyCommonNamesAndNullPlacedInAreValid() {
        MethodObserver methodObserver = observer.forMethod("emptyCommonNamesAndNullPlacedInAreValid");
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("piperales"),
                TaxonomicOrder.of("Piperales"),
                description(),
                Set.of(),
                null, null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        PlantOrder order = new PlantOrder(null, null, null, null, null, null);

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
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("piperales"),
                TaxonomicOrder.of("Piperales"),
                description(),
                Set.of(),
                null, null);

        PlantOrder updated = order.withPlacedIn(CladeName.of("magnoliids"));

        assertThat(updated.placedIn()).isEqualTo(CladeName.of("magnoliids"));
        assertThat(order.placedIn()).isNull();
    }

    @Test
    void placedIn_isViolatedWhenNotACladeName() {
        MethodObserver methodObserver = observer.forMethod("placedIn_isViolatedWhenNotACladeName");
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("piperales"),
                TaxonomicOrder.of("Piperales"),
                description(),
                Set.of(),
                CladeName.of("Not A Slug"), null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".order.placedIn");
    }

    /** A common name past {@link CommonName#MAX_LABEL_LENGTH} is reported by the order's own invariants. */
    @Test
    void overLongCommonNameIsReported() {
        MethodObserver methodObserver = observer.forMethod("overLongCommonNameIsReported");
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("lamiales"),
                TaxonomicOrder.of("Lamiales"),
                description(),
                Set.of(CommonName.of("x".repeat(CommonName.MAX_LABEL_LENGTH + 1))),
                null, null);

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".order.commonNames.[0].label");
    }

    @Test
    void withDescriptionReplacesOnlyTheDescription() {
        PlantOrder order = new PlantOrder(PlantOrderName.of("lamiales"), TaxonomicOrder.of("Lamiales"), description(),
                Set.of(CommonName.of("mints")), CladeName.of("lamiids"), null);
        Description replacement = description();

        PlantOrder updated = order.withDescription(replacement);

        assertThat(updated).isEqualTo(new PlantOrder(order.name(), order.order(), replacement, order.commonNames(),
                order.placedIn(), null));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
