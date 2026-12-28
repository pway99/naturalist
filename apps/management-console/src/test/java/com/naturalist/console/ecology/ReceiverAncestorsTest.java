package com.naturalist.console.ecology;

import java.util.Arrays;
import java.util.HashSet;
import com.naturalist.catalog.EntityRef;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The walk up a ladder each receiver's {@code ancestors} ends with: nearest first, stopping at an uncatalogued rank. */
class ReceiverAncestorsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final InsectsDomain INSECTS = new InsectsDomain();
    private static final InsectSpeciesName HONEY_BEE = InsectSpeciesName.of("apis-mellifera");
    private static final InsectGenusName APIS = InsectGenusName.of("apis");
    private static final InsectFamilyName APIDAE = InsectFamilyName.of("apidae");
    private static final InsectOrderName HYMENOPTERA = InsectOrderName.of("hymenoptera");

    @Test
    void of_aSpecies_listsGenusFamilyOrder_nearestFirst() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(APIS, APIDAE, HYMENOPTERA));
        ladder.parent(HONEY_BEE, APIS);
        ladder.parent(APIS, APIDAE);
        ladder.parent(APIDAE, HYMENOPTERA);
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);

        Map<EntityRef, List<EntityRef>> answer = ladder.of(INSECTS, Set.of(bee));

        assertThat(answer.get(bee)).containsExactly(
                new EntityRef(INSECTS, APIS), new EntityRef(INSECTS, APIDAE), new EntityRef(INSECTS, HYMENOPTERA));
    }

    @Test
    void of_anUncataloguedParent_stopsTheWalk() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(APIS, HYMENOPTERA));
        ladder.parent(HONEY_BEE, APIS);
        ladder.parent(APIS, APIDAE);
        ladder.parent(APIDAE, HYMENOPTERA);
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);
        EntityRef genus = new EntityRef(INSECTS, APIS);
        EntityRef order = new EntityRef(INSECTS, HYMENOPTERA);

        Map<EntityRef, List<EntityRef>> answer = ladder.of(INSECTS, Set.of(bee, genus, order));

        assertThat(answer.get(bee)).containsExactly(genus);
        assertThat(answer.get(genus)).isEmpty();
        assertThat(answer.get(order)).isEmpty();
    }

    @Test
    void constructor_withoutCatalogued_isRefused() {
        assertThatThrownBy(() -> new ReceiverAncestors(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("catalogued");
    }

    @Test
    void of_withoutADomainOrSubjects_isRefused() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of());

        assertThatThrownBy(() -> ladder.of(null, Set.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("domain");
        assertThatThrownBy(() -> ladder.of(INSECTS, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    void parent_withoutAChild_recordsNothingAndCountsIt() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(APIS));
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);

        ladder.parent(null, APIS);

        assertThat(counts.violations("ReceiverAncestors.parent.child")).hasSize(1);
        assertThat(ladder.of(INSECTS, Set.of(bee)).get(bee)).isEmpty();
    }

    @Test
    void of_anInvalidOrMissingSubject_isCountedAndLeftOut_andTheOthersAreAnswered() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(APIS));
        ladder.parent(HONEY_BEE, APIS);
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);
        Set<EntityRef> subjects = new HashSet<>(Arrays.asList(bee, new EntityRef(INSECTS, null), null));

        Map<EntityRef, List<EntityRef>> answer = ladder.of(INSECTS, subjects);

        assertThat(answer).containsOnly(Map.entry(bee, List.of(new EntityRef(INSECTS, APIS))));
        assertThat(counts.violationsUnder("ReceiverAncestors.of.subject")).isNotEmpty();
    }

    @Test
    void constructor_anInvalidCataloguedName_isCounted_andStopsTheWalkOnlyThere() {
        InsectGenusName broken = InsectGenusName.of("Not A Slug");
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);
        EntityRef genus = new EntityRef(INSECTS, APIS);

        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(broken, APIDAE));
        ladder.parent(HONEY_BEE, broken);
        ladder.parent(APIS, APIDAE);

        Map<EntityRef, List<EntityRef>> answer = ladder.of(INSECTS, Set.of(bee, genus));
        assertThat(answer.get(bee)).isEmpty();
        assertThat(answer.get(genus)).containsExactly(new EntityRef(INSECTS, APIDAE));
        assertThat(counts.violationsUnder("ReceiverAncestors.constructor.cataloguedName")).isNotEmpty();
    }

    @Test
    void parent_aParentThatBreaksItsRules_recordsNothingAndCountsIt() {
        ReceiverAncestors ladder = new ReceiverAncestors(Set.of(APIS));
        EntityRef bee = new EntityRef(INSECTS, HONEY_BEE);

        ladder.parent(HONEY_BEE, InsectGenusName.of("Not A Slug"));

        assertThat(counts.violations("ReceiverAncestors.parent.parent")).hasSize(1);
        assertThat(ladder.of(INSECTS, Set.of(bee)).get(bee)).isEmpty();
    }

    @Test
    void parent_withoutAParent_isNoFault() {
        new ReceiverAncestors(Set.of(APIS)).parent(HONEY_BEE, null);

        assertThat(counts.violationsUnder("ReceiverAncestors.parent")).isEmpty();
    }
}
