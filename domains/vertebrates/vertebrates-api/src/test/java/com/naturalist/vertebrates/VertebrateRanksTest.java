package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateRanksTest {

    private static final Observer observer = Observer.forClass(VertebrateRanksTest.class);

    private static final Description DESCRIPTION = new Description("a", "b", "c", "d");

    @Test
    void anOrderIsValid_placedOrNot() {
        assertThat(violations(order(VertebrateGroup.BIRD, CladeName.of("aves")))).isEmpty();
        assertThat(violations(order(VertebrateGroup.BIRD, null))).isEmpty();
    }

    @Test
    void anOrderMustSayItsGroup() {
        assertThat(violations(order(null, null))).containsExactly(".rank.group");
    }

    @Test
    void aFamilyIsValid_withAndWithoutAPlacementOfItsOwn() {
        assertThat(violations(family(CladeName.of("serpentes")))).isEmpty();
        assertThat(violations(family(null))).isEmpty();
        assertThat(violations(family(CladeName.of("Not A Slug")))).containsExactly(".rank.placedIn");
    }

    @Test
    void anEmptyGenusReportsEveryComponentItNeeds() {
        assertThat(violations(new VertebrateGenus(null, null, null, null, null, null, null)))
                .contains(".rank.name", ".rank.familyName", ".rank.family", ".rank.genus", ".rank.description",
                        ".rank.commonNames");
    }

    @Test
    void anEmptySpeciesReportsEveryComponentItNeeds() {
        assertThat(violations(new VertebrateSpecies(null, null, null, null, null, null)))
                .contains(".rank.name", ".rank.genusName", ".rank.epithet", ".rank.description", ".rank.commonNames");
    }

    private static VertebrateOrder order(VertebrateGroup group, CladeName placedIn) {
        return new VertebrateOrder(VertebrateOrderName.of("piciformes"), group, TaxonomicOrder.of("Piciformes"),
                DESCRIPTION, Set.of(CommonName.of("woodpeckers and allies")), placedIn, null);
    }

    private static VertebrateFamily family(CladeName placedIn) {
        return new VertebrateFamily(VertebrateFamilyName.of("viperidae"), VertebrateOrderName.of("squamata"),
                TaxonomicFamily.of("Viperidae"), DESCRIPTION, Set.of(), placedIn, EolPageId.of("8116"));
    }

    private static List<String> violations(NamedEntity<?> rank) {
        MethodObserver methodObserver = observer.forMethod("violations");
        InvariantObservation result = methodObserver.namedEntity(rank, "rank");
        return List.copyOf(result.violationNamesRemovingPrefix(methodObserver.observationPoint()));
    }
}
