package com.naturalist.plants;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored order row's clade placement maps as stored; whether the clade exists is the reader's question. */
class PlantOrderDboTest {

    private static final Observer observer = Observer.forClass(PlantOrderDboTest.class);

    @Test
    void aPlacementNamingNoKnownClade_isKeptAsStored() {
        PlantOrder order = row("unobtainium-clade").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("unobtainium-clade"));
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacementThatIsNoCladeName_isKept_andLeavesTheOrderInvalid() {
        PlantOrder order = row("Not A Slug").toEntity(Set.of());

        assertThat(order.placedIn()).isEqualTo(CladeName.of("Not A Slug"));
        assertThat(violationsOf(order)).containsExactly(".order.placedIn");
    }

    @Test
    void noPlacement_isNull() {
        PlantOrder order = row(null).toEntity(Set.of());

        assertThat(order.placedIn()).isNull();
        assertThat(violationsOf(order)).isEmpty();
    }

    @Test
    void aPlacement_roundTrips() {
        PlantOrder order = row("magnoliids").toEntity(Set.of());

        assertThat(PlantOrderDbo.from(order).placedIn).isEqualTo("magnoliids");
    }

    private static PlantOrderDbo row(String placedIn) {
        PlantOrderDbo row = new PlantOrderDbo();
        row.name = "piperales";
        row.taxonomicOrder = "Piperales";
        row.placedIn = placedIn;
        row.descriptionPreschool = "preschool";
        row.descriptionElementary = "elementary";
        row.descriptionSecondary = "secondary";
        row.descriptionUniversity = "university";
        return row;
    }

    private static Set<String> violationsOf(PlantOrder order) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(order, "order").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
