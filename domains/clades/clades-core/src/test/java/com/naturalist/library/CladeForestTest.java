package com.naturalist.library;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The forest refuses stored structure its writer guarantees and a read cannot answer around (J4): two clades of one
 * name, or two bookmarks on one EOL node, leave a trail with no correct answer. It builds every trail in {@code of}, so
 * nothing in it changes after it is built.
 */
class CladeForestTest {

    private static final EolPageId NODE = EolPageId.of("1");

    @Test
    void of_twoBookmarksOnOneNode_isRefused() {
        List<CladeInfo> clades = List.of(onEol("first-clade", NODE), onEol("second-clade", NODE));

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueBookmark");
    }

    @Test
    void of_twoCladesOfOneName_isRefused() {
        List<CladeInfo> clades = List.of(onEol("same-clade", NODE), onEol("same-clade", EolPageId.of("2")));

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueName");
    }

    @Test
    void of_aNullClade_isRefused() {
        List<CladeInfo> clades = new ArrayList<>();
        clades.add(null);

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of()))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void of_aLineageUnderNoPageId_isRefused() {
        Map<EolPageId, EolLineage> lineages = Map.of(EolPageId.of(""), EolLineage.of(List.of()));

        assertThatThrownBy(() -> CladeForest.of(List.of(), lineages))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineages.node");
    }

    @Test
    void of_aNullLineage_isRefused() {
        Map<EolPageId, EolLineage> lineages = Collections.singletonMap(NODE, null);

        assertThatThrownBy(() -> CladeForest.of(List.of(), lineages))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineages.lineage");
    }

    @Test
    void of_buildsEveryTrail_aStandaloneCladeToo() {
        CladeName first = CladeName.of("first-clade");
        CladeName second = CladeName.of("second-clade");
        CladeForest forest = CladeForest.of(List.of(onEol("first-clade", NODE), onEol("second-clade",
                EolPageId.of("2"))), Map.of());

        assertThat(forest.trail(first)).isSameAs(forest.trail(first));
        assertThat(forest.trail(second)).isSameAs(forest.trail(second));
        assertThat(forest.trail(second).getLast().name()).isEqualTo(second);
    }

    @Test
    void empty_hasNoCladesAndNoRoots() {
        CladeForest forest = CladeForest.empty();

        assertThat(forest.roots()).isEmpty();
        assertThat(forest.clade(CladeName.of("first-clade"))).isEmpty();
        assertThat(forest.trail(CladeName.of("first-clade"))).isEmpty();
    }

    private static CladeInfo onEol(String name, EolPageId node) {
        return CladeInfo.of(CladeName.of(name), name, description(), CladeInfo.OnEol.of(node));
    }

    private static Description description() {
        return new Description("A preschool line.", "An elementary line.", "A secondary line.", "A university line.");
    }
}
