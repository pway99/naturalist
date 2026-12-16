package com.naturalist.console.ecology;

import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The walk up a ladder each receiver's {@code ancestors} ends with: nearest first, stopping at an uncatalogued rank. */
class ReceiverAncestorsTest {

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
}
