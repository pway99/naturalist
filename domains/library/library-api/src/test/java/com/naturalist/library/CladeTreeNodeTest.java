package com.naturalist.library;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeTreeNodeTest {

    private static final Observer observer = Observer.forClass(CladeTreeNodeTest.class);

    @Test
    void validCladeTreeNode_hasNoInvariantViolations() {
        MethodObserver mo = observer.forMethod("validCladeTreeNode_hasNoInvariantViolations");

        CladeQuery.CladeTreeNode leaf = new CladeQuery.CladeTreeNode(
                "lepidoptera", "Lepidoptera", Optional.of(LinealRank.ORDER), List.of());
        CladeQuery.CladeTreeNode node = new CladeQuery.CladeTreeNode(
                "holometabola", "Holometabola", Optional.empty(), List.of(leaf));

        InvariantObservation result = mo.observable(node, "node");
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullComponents_reportInvariantViolations() {
        MethodObserver mo = observer.forMethod("nullComponents_reportInvariantViolations");

        CladeQuery.CladeTreeNode node = new CladeQuery.CladeTreeNode(null, null, null, null);

        InvariantObservation result = mo.observable(node, "node");
        assertThat(result.violationNamesRemovingPrefix(mo.observationPoint()))
                .containsExactlyInAnyOrder(".node.slug", ".node.displayName", ".node.rank", ".node.children");
    }

    @Test
    void invalidChild_isReportedUnderItsParent() {
        MethodObserver mo = observer.forMethod("invalidChild_isReportedUnderItsParent");

        CladeQuery.CladeTreeNode child = new CladeQuery.CladeTreeNode(
                "Not A Slug", "Lepidoptera", Optional.of(LinealRank.ORDER), List.of());
        CladeQuery.CladeTreeNode node = new CladeQuery.CladeTreeNode(
                "holometabola", "Holometabola", Optional.empty(), List.of(child));

        InvariantObservation result = mo.observable(node, "node");
        assertThat(result.violationNamesRemovingPrefix(mo.observationPoint()))
                .containsExactlyInAnyOrder(".node.children.slug");
    }
}
