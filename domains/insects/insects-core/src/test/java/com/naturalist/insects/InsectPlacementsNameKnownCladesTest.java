package com.naturalist.insects;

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
 * Every clade placement in the insects catalog names a clade the tree of life knows. A placement is a plain
 * clade name with no foreign key, so a stale or misspelt one would otherwise surface only as a page with no
 * life stages and a shallower trail; here it fails the build instead.
 */
class InsectPlacementsNameKnownCladesTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery treeOfLifeQuery;

    @Test
    void everyPlacementInTheCatalog_namesAKnownClade() {
        Map<String, CladeName> placements = new TreeMap<>();
        nte.getNamed(InsectOrderTestEntitySource.class).entityStream()
                .filter(o -> o.placedIn() != null)
                .forEach(o -> placements.put(NamedValues.value(o.name()), o.placedIn()));
        nte.getNamed(InsectFamilyTestEntitySource.class).entityStream()
                .filter(f -> f.placedIn() != null)
                .forEach(f -> placements.put(NamedValues.value(f.name()), f.placedIn()));
        nte.getNamed(InsectGenusTestEntitySource.class).entityStream()
                .filter(g -> g.placedIn() != null)
                .forEach(g -> placements.put(NamedValues.value(g.name()), g.placedIn()));
        nte.getNamed(InsectSpeciesTestEntitySource.class).entityStream()
                .filter(s -> s.placedIn() != null)
                .forEach(s -> placements.put(NamedValues.value(s.name()), s.placedIn()));

        assertThat(placements).isNotEmpty();
        Map<String, CladeName> unknown = new TreeMap<>();
        placements.forEach((taxon, clade) -> {
            if (treeOfLifeQuery.getByName(clade).isEmpty()) {
                unknown.put(taxon, clade);
            }
        });
        assertThat(unknown).as("taxa placed in a clade the tree of life does not know").isEmpty();
    }
}
