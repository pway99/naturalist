package com.naturalist.console.graph;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.Neighbourhood;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@link GraphView#of}: what it draws from a neighbourhood, and what it leaves out of a broken one. */
class GraphViewTest {

    private static final EntityRefLinker LINKER = ref -> "/somewhere";

    private final EntityRef swallowtail = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    private final EntityRef pipevine = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    private final EntityRef buckeye = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aesculus-californica"));

    private final GraphNode focusNode = new GraphNode(swallowtail,
            new NodeSummary(swallowtail, "insect", "Pipevine swallowtail", null, null, true));

    @Test
    void of_anUncataloguedNode_readsItsSlugAsWords() {
        GraphView view = GraphView.of(new Neighbourhood(swallowtail, List.of(focusNode, new GraphNode(buckeye, null)),
                List.of(new Relation(swallowtail, "adult drinks nectar", buckeye, null, null))), LINKER);

        GraphView.Node node = view.node("plants/aesculus-californica");
        assertThat(node).isNotNull();
        assertThat(node.label()).isEqualTo("Aesculus californica");
        assertThat(node.known()).isFalse();
        assertThat(node.url()).isNull();
    }

    @Test
    void of_aLinkToANodeThatIsNotDrawn_orABrokenLink_isLeftOut() {
        Relation drawn = new Relation(swallowtail, "larva eats", pipevine, null, null);
        Relation dangling = new Relation(swallowtail, "adult drinks nectar", buckeye, null, null);
        Relation unlabelled = new Relation(swallowtail, null, pipevine, null, null);

        GraphView view = GraphView.of(new Neighbourhood(swallowtail,
                List.of(focusNode, new GraphNode(pipevine, null)), List.of(drawn, dangling, unlabelled)), LINKER);

        assertThat(view.links()).extracting(GraphView.Link::label).containsExactly("larva eats");
        assertThat(view.nodes()).hasSize(2);
    }

    @Test
    void of_withoutANeighbourhood_orIdOfABrokenRef_throws() {
        assertThatThrownBy(() -> GraphView.of(null, LINKER)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> GraphView.idOf(new EntityRef(null, InsectSpeciesName.of("battus-philenor"))))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void node_null_isNoNode() {
        GraphView view = GraphView.of(new Neighbourhood(swallowtail, List.of(focusNode), List.of()), LINKER);

        assertThat(view.node(null)).isNull();
    }
}
