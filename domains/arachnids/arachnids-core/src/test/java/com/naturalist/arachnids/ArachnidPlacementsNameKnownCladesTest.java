package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every clade placement in the arachnids catalog names a clade the tree of life knows. A placement is a plain
 * clade name with no foreign key, so a stale or misspelt one would otherwise surface only as an order page with
 * no Tree of Life row; here it fails the build instead.
 */
class ArachnidPlacementsNameKnownCladesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery treeOfLifeQuery;

    @Test
    void everyPlacementInTheCatalog_namesAKnownClade() {
        Map<String, CladeName> placements = new TreeMap<>();
        nte.getNamed(ArachnidOrderTestEntitySource.class).entityStream()
                .filter(o -> o.placedIn() != null)
                .forEach(o -> placements.put(NamedValues.value(o.name()), o.placedIn()));

        assertThat(placements).isNotEmpty();
        Map<String, CladeName> unknown = new TreeMap<>();
        placements.forEach((order, clade) -> {
            if (treeOfLifeQuery.getByName(clade).isEmpty()) {
                unknown.put(order, clade);
            }
        });
        assertThat(unknown).as("orders placed in a clade the tree of life does not know").isEmpty();
    }
}
