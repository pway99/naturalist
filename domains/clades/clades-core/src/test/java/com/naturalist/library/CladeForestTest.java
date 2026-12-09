package com.naturalist.library;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The forest refuses stored structure its writer guarantees and a read cannot answer around (J4): two clades of one
 * name, or two bookmarks on one EOL node, leave a trail with no correct answer.
 */
class CladeForestTest {

    private static final EolPageId NODE = EolPageId.of("1");

    @Test
    void of_twoBookmarksOnOneNode_isRefused() {
        List<CladeInfo> clades = List.of(onEol("first-clade", NODE), onEol("second-clade", NODE));

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of(), Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueBookmark");
    }

    @Test
    void of_twoCladesOfOneName_isRefused() {
        List<CladeInfo> clades = List.of(onEol("same-clade", NODE), onEol("same-clade", EolPageId.of("2")));

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of(), Map.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueName");
    }

    @Test
    void of_aNullClade_isRefused() {
        List<CladeInfo> clades = new ArrayList<>();
        clades.add(null);

        assertThatThrownBy(() -> CladeForest.of(clades, Map.of(), Map.of()))
                .isInstanceOf(InvariantViolationException.class);
    }

    private static CladeInfo onEol(String name, EolPageId node) {
        return CladeInfo.of(CladeName.of(name), name, description(), CladeInfo.OnEol.of(node));
    }

    private static Description description() {
        return new Description("A preschool line.", "An elementary line.", "A secondary line.", "A university line.");
    }
}
