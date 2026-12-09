package com.naturalist.library;

import com.naturalist.clades.CladeName;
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
        MethodObserver methodObserver = observer.forMethod("validCladeTreeNode_hasNoInvariantViolations");

        TreeOfLifeQuery.CladeTreeNode leaf = TreeOfLifeQuery.CladeTreeNode.of(
                CladeName.of("lepidoptera"), "Lepidoptera", Optional.of(LinealRank.ORDER), List.of());
        TreeOfLifeQuery.CladeTreeNode node = TreeOfLifeQuery.CladeTreeNode.of(
                CladeName.of("holometabola"), "Holometabola", Optional.empty(), List.of(leaf));

        InvariantObservation result = methodObserver.observable(node, "node");
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullComponents_reportInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("nullComponents_reportInvariantViolations");

        TreeOfLifeQuery.CladeTreeNode node = TreeOfLifeQuery.CladeTreeNode.of(null, null, null, null);

        InvariantObservation result = methodObserver.observable(node, "node");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".node.name", ".node.displayName", ".node.rank", ".node.children");
    }

    @Test
    void invalidChild_isReportedUnderItsParent() {
        MethodObserver methodObserver = observer.forMethod("invalidChild_isReportedUnderItsParent");

        TreeOfLifeQuery.CladeTreeNode child = TreeOfLifeQuery.CladeTreeNode.of(
                CladeName.of("Not A Slug"), "Lepidoptera", Optional.of(LinealRank.ORDER), List.of());
        TreeOfLifeQuery.CladeTreeNode node = TreeOfLifeQuery.CladeTreeNode.of(
                CladeName.of("holometabola"), "Holometabola", Optional.empty(), List.of(child));

        InvariantObservation result = methodObserver.observable(node, "node");
        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".node.children.name");
    }
}
