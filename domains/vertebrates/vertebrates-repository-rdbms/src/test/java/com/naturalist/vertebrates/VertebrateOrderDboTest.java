package com.naturalist.vertebrates;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored order row's clade placement maps as stored; whether the clade exists is the reader's question. */
class VertebrateOrderDboTest {

    private static final Observer observer = Observer.forClass(VertebrateOrderDboTest.class);

    @Test
    void aPlacementNamingNoKnownClade_isKeptAsStored() {
        VertebrateOrder order = row("unobtainium-clade").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("unobtainium-clade"));
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacementThatIsNoCladeName_isKept_andLeavesTheOrderInvalid() {
        VertebrateOrder order = row("Not A Slug").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("Not A Slug"));
        assertThat(violationsOf(order)).containsExactly(".order.placedIn");
    }

    @Test
    void noPlacement_isNull() {
        VertebrateOrder order = row(null).toEntity(Set.of());

        assertThat(order.placedIn()).isNull();
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacement_roundTrips() {
        VertebrateOrder order = row("vertebratea").toEntity(Set.of());

        assertThat(VertebrateOrderDbo.from(order).placedIn).isEqualTo("vertebratea");
    }

    private static VertebrateOrderDbo row(String placedIn) {
        VertebrateOrderDbo row = new VertebrateOrderDbo();
        row.name = "apodiformes";
        row.vertebrateGroup = "BIRD";
        row.taxonomicOrder = "Apodiformes";
        row.placedIn = placedIn;
        row.descriptionPreschool = "preschool";
        row.descriptionElementary = "elementary";
        row.descriptionSecondary = "secondary";
        row.descriptionUniversity = "university";
        return row;
    }

    private static Set<String> violationsOf(VertebrateOrder order) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(order, "order").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
