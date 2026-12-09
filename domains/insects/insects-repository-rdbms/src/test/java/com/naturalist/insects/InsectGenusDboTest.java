package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored genus row's clade placement maps as stored; whether the clade exists is the reader's question. */
class InsectGenusDboTest {

    private static final Observer observer = Observer.forClass(InsectGenusDboTest.class);

    @Test
    void aPlacementNamingNoKnownClade_isKeptAsStored() {
        InsectGenusInfo genus = row("unobtainium-clade").toEntity(Set.of());

        assertThat(genus.placedIn()).isEqualTo(CladeName.of("unobtainium-clade"));
        assertThat(violationsOf(genus)).isEmpty();
    }

    @Test
    void aPlacementThatIsNoCladeName_isKept_andLeavesTheGenusInvalid() {
        InsectGenusInfo genus = row("Not A Slug").toEntity(Set.of());

        assertThat(genus.placedIn()).isEqualTo(CladeName.of("Not A Slug"));
        assertThat(violationsOf(genus)).containsExactly(".genus.placedIn");
    }

    @Test
    void noPlacement_isNull() {
        InsectGenusInfo genus = row(null).toEntity(Set.of());

        assertThat(genus.placedIn()).isNull();
        assertThat(violationsOf(genus)).isEmpty();
    }

    @Test
    void aPlacement_roundTrips() {
        InsectGenusInfo genus = row("anthophila").toEntity(Set.of());

        assertThat(InsectGenusDbo.from(genus).placedIn).isEqualTo("anthophila");
    }

    private static InsectGenusDbo row(String placedIn) {
        InsectGenusDbo row = new InsectGenusDbo();
        row.name = "apis";
        row.familyName = "apidae";
        row.taxonomicGenus = "Apis";
        row.placedIn = placedIn;
        row.descriptionPreschool = "preschool";
        row.descriptionElementary = "elementary";
        row.descriptionSecondary = "secondary";
        row.descriptionUniversity = "university";
        return row;
    }

    private static Set<String> violationsOf(InsectGenusInfo genus) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(genus, "genus").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
