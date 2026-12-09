package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored order row's clade placement maps as stored; whether the clade exists is the reader's question. */
class ArachnidOrderDboTest {

    private static final Observer observer = Observer.forClass(ArachnidOrderDboTest.class);

    @Test
    void aPlacementNamingNoKnownClade_isKeptAsStored() {
        ArachnidOrder order = row("unobtainium-clade").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("unobtainium-clade"));
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacementThatIsNoCladeName_isKept_andLeavesTheOrderInvalid() {
        ArachnidOrder order = row("Not A Slug").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("Not A Slug"));
        assertThat(violationsOf(order)).containsExactly(".order.placedIn");
    }

    @Test
    void noPlacement_isNull() {
        ArachnidOrder order = row(null).toEntity(Set.of());

        assertThat(order.placedIn()).isNull();
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacement_roundTrips() {
        ArachnidOrder order = row("arachnida").toEntity(Set.of());

        assertThat(ArachnidOrderDbo.from(order).placedIn).isEqualTo("arachnida");
    }

    private static ArachnidOrderDbo row(String placedIn) {
        ArachnidOrderDbo row = new ArachnidOrderDbo();
        row.name = "araneae";
        row.taxonomicOrder = "Araneae";
        row.placedIn = placedIn;
        row.descriptionPreschool = "preschool";
        row.descriptionElementary = "elementary";
        row.descriptionSecondary = "secondary";
        row.descriptionUniversity = "university";
        return row;
    }

    private static Set<String> violationsOf(ArachnidOrder order) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(order, "order").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
