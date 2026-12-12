package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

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

    private static TreeOfLifeQuery.CladeTreeNode node(String slug, String display, Optional<LinealRank> rank,
                                                      TreeOfLifeQuery.CladeTreeNode... children) {
        return TreeOfLifeQuery.CladeTreeNode.of(CladeName.of(slug), display, rank, List.of(children));
    }

    /** Eukaryota › {Animalia › Arthropoda › {Insecta, Arachnida, Malacostraca}, Plantae}; Malacostraca is uncatalogued. */
    private static final TreeOfLifeQuery.CladeTreeNode TREE = node("eukaryota", "Eukaryota", Optional.empty(),
            node("animalia", "Animalia", Optional.of(LinealRank.KINGDOM),
                    node("arthropoda", "Arthropoda", Optional.of(LinealRank.PHYLUM),
                            node("insecta", "Insecta", Optional.of(LinealRank.CLASS)),
                            node("arachnida", "Arachnida", Optional.of(LinealRank.CLASS)),
                            node("malacostraca", "Malacostraca", Optional.of(LinealRank.CLASS)))),
            node("plantae", "Plantae", Optional.of(LinealRank.KINGDOM)));

    private static final Set<CladeName> CATALOGUES =
            Set.of(CladeName.of("insecta"), CladeName.of("arachnida"), CladeName.of("plantae"));

    private static List<List<String>> routes(String slug) {
        return TREE.peerRoutes(CladeName.of(slug), CATALOGUES).stream()
                .map(route -> route.stream().map(TreeOfLifeQuery.CladeTreeNode::displayName).toList())
                .toList();
    }

    @Test
    void peerRoutes_crossToTheOtherCataloguesOfTheSameRank() {
        assertThat(routes("insecta")).containsExactly(List.of("Arachnida"));
        assertThat(routes("arachnida")).containsExactly(List.of("Insecta"));
        assertThat(routes("animalia")).containsExactly(List.of("Plantae"));
    }

    @Test
    void peerRoutes_runFromThePeerDownToEachCatalogueInIt() {
        assertThat(routes("plantae")).containsExactly(
                List.of("Animalia", "Arthropoda", "Insecta"),
                List.of("Animalia", "Arthropoda", "Arachnida"));
    }

    @Test
    void peerRoutes_areEmpty_whenNoPeerHoldsACatalogue_orTheCladeIsUnknownOrUnranked() {
        assertThat(routes("arthropoda")).isEmpty();
        assertThat(routes("eukaryota")).isEmpty();
        assertThat(routes("unobtainium-clade")).isEmpty();
    }
}
