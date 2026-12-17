package com.naturalist.arachnids;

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

class ArachnidOrderTest {

    private static final Observer observer = Observer.forClass(ArachnidOrderTest.class);

    @Test
    void fullyPopulatedOrderIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedOrderIsValid");
        ArachnidOrder order = order(CladeName.of("arachnida"));

        InvariantObservation result = methodObserver.namedEntity(order, "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void anUnplacedOrderIsValid() {
        MethodObserver methodObserver = observer.forMethod("anUnplacedOrderIsValid");

        InvariantObservation result = methodObserver.namedEntity(order(null), "order");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedCladeName() {
        ArachnidOrder order = order(null);

        ArachnidOrder updated = order.withPlacedIn(CladeName.of("arachnida"));

        assertThat(updated.placedIn()).isEqualTo(CladeName.of("arachnida"));
        assertThat(order.placedIn()).isNull();
    }

    @Test
    void placedIn_isViolatedWhenNotACladeName() {
        MethodObserver methodObserver = observer.forMethod("placedIn_isViolatedWhenNotACladeName");

        InvariantObservation result = methodObserver.namedEntity(order(CladeName.of("Not A Slug")), "order");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".order.placedIn");
    }

    @Test
    void withDescriptionReplacesOnlyTheDescription() {
        ArachnidOrder order = order(CladeName.of("arachnida"));
        Description replacement = new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(),
                RandomValue.string());

        assertThat(order.withDescription(replacement)).isEqualTo(new ArachnidOrder(order.name(), order.order(),
                replacement, order.commonNames(), order.placedIn(), null));
    }

    private static ArachnidOrder order(CladeName placedIn) {
        return new ArachnidOrder(
                ArachnidOrderName.of("araneae"),
                TaxonomicOrder.of("Araneae"),
                new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string()),
                Set.of(CommonName.of("spiders")),
                placedIn, null);
    }
}
