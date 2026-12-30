package com.naturalist.vertebrates;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every clade the catalogue places an order or a family in is one the tree of life knows. A placement has no foreign
 * key, so a misspelt one would otherwise surface only as a page with no Tree of Life row.
 */
class VertebratePlacementsNameKnownCladesTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery treeOfLifeQuery;

    @Test
    void everyPlacementNamesAKnownClade() {
        Set<CladeName> placements = Stream.concat(
                nte.getNamed(VertebrateOrderTestEntitySource.class).entityStream()
                        .map(VertebrateOrder::placedIn),
                nte.getNamed(VertebrateFamilyTestEntitySource.class).entityStream()
                        .map(VertebrateFamily::placedIn))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        assertThat(placements).containsExactlyInAnyOrder(
                CladeName.of("aves"), CladeName.of("reptilia"), CladeName.of("serpentes"));
        assertThat(placements).allSatisfy(clade -> assertThat(treeOfLifeQuery.getByName(clade)).isPresent());
    }
}
